package dev.qborder.argon.gui.screens

import dev.qborder.argon.cfg.ApplyEffect
import dev.qborder.argon.cfg.ArgonFeatures
import dev.qborder.argon.cfg.ConfigRegistry
import dev.qborder.argon.cfg.ConfigStore
import dev.qborder.argon.cfg.FeatureRegistry
import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.input.InputPoller
import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.options.Collapsible
import dev.qborder.argon.gui.options.Control
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionFlag
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.Icon
import dev.qborder.argon.gui.render.Tooltip
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.render.blur.ArgonBlurRenderer
import dev.qborder.argon.gui.widgets.ArgonToast
import dev.qborder.argon.gui.widgets.BackButton
import dev.qborder.argon.gui.widgets.Button
import dev.qborder.argon.gui.widgets.ButtonVariant
import dev.qborder.argon.gui.widgets.IconButton
import dev.qborder.argon.gui.widgets.Modal
import dev.qborder.argon.gui.widgets.SearchWidget
import dev.qborder.argon.util.ChunkReloadUtil
import dev.qborder.argon.util.ScreenUtil
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import kotlin.math.max
import kotlin.math.min

class ConfigScreen(private val parent: Screen?) : Screen(Component.translatable("argon.screen.config.title")) {

    private companion object {
        const val TAB_HEIGHT = 20
        const val TAB_INDICATOR_SPEED = 0.25f
        const val SIDEBAR_EXPANDED_W = 120
        const val SIDEBAR_COLLAPSED_W = 28
        const val SIDEBAR_ANIM_SPEED = 0.22f
        const val SIDEBAR_MORPH_THRESHOLD = 0.4f
        const val HEADER_H = 34
        const val TOPBAR_H = 34
        const val FOOTER_H = 36
        const val SEARCH_H = 18
        const val SEARCH_GAP = 6
        const val HEADER_SEARCH_W = 116
        const val TOPBAR_TAB_GAP = 3
        const val TOPBAR_DIVIDER_GAP = 10
        const val PANEL_MAX_W = 520
        const val PANEL_MAX_H = 360
        const val APPLY_FLASH_MS = 800L
    }

    private val pageStack = PageStack()
    private val pages: List<OptionPage> get() = pageStack.current().pages
    private val scroll = ScrollController { pageStack.current() }

    private var activePage: Int
        get() = pageStack.current().activePage
        set(value) { pageStack.current().activePage = value }

    private var tabIndicatorPos: Float
        get() = pageStack.current().tabIndicatorY
        set(value) { pageStack.current().tabIndicatorY = value }
    private var tabIndicatorTargetPos: Float
        get() = pageStack.current().tabIndicatorTargetY
        set(value) { pageStack.current().tabIndicatorTargetY = value }
    private var tabIndicatorInitialized: Boolean
        get() = pageStack.current().tabIndicatorInitialized
        set(value) { pageStack.current().tabIndicatorInitialized = value }

    private var activeModal: Modal? = null
    private var focusedOption: Option<*>? = null
    private var blurredThisFrame = false

    private var hasChanges = false
    private var applyFlashUntil = 0L
    private var pendingRestart = false
    private var lastApplyFlashState = false
    private var lastDirtyCount = -1

    private var activeNavStyle = UiConfig.navStyle
    private var activeSearchStyle = UiConfig.searchStyle
    private val isTopbar: Boolean get() = activeNavStyle != "sidebar"
    private val isHeaderSearch: Boolean get() = activeSearchStyle != "floating"

    private var sidebarCollapsed = UiConfig.sidebarCollapsed
    private var sidebarAnimW = if (UiConfig.sidebarCollapsed) SIDEBAR_COLLAPSED_W.toFloat() else SIDEBAR_EXPANDED_W.toFloat()
    private var sidebarProgress = 1f

    private var searchBar: SearchWidget? = null
    private var searchQuery = ""
    private var filteredGroups: List<OptionGroup> = emptyList()

    private var panelX = 0
    private var panelY = 0
    private var panelW = 0
    private var panelH = 0
    private var sidebarW = 0
    private var contentX = 0
    private var contentY = 0
    private var contentW = 0
    private var contentH = 0

    private val tabBtns = mutableListOf<Button>()
    private lateinit var settingsBtn: Button
    private lateinit var applyBtn: Button
    private lateinit var doneBtn: Button
    private lateinit var collapseBtn: Button
    private val backBtn = BackButton(
        panelX = { panelX },
        panelY = { panelY },
        headerH = { if (isTopbar) TOPBAR_H else HEADER_H },
        title = { pageStack.current().title }
    )

    override fun init() {
        InputPoller.reset()
        activeNavStyle = UiConfig.navStyle
        activeSearchStyle = UiConfig.searchStyle
        Colors.applyPreset(UiConfig.accentPreset)
        pendingRestart = IconButton.pendingRestart
        if (!UiConfig.settingsViewed) {
            UiConfig.settingsViewed = true
            UiConfig.save()
        }

        if (pageStack.depth() == 0) {
            pageStack.push(
                PageView(
                    title = Component.translatable("argon.screen.config.title"),
                    pages = ArgonPages.createAll()
                )
            )
        }

        computeLayout()
        CollapseMemory.restorePages(pages)
        OptionRenderer.clearHover()
        EntryAnimation.onScreenOpen()

        buildTabs()
        buildSettingsBtn()
        buildCollapseBtn()
        buildFooterButtons()
        buildSearchBar()
        layoutControls()

        setupListeners()
        recalcScroll()

        if (activeModal == null && ChangelogModal.shouldShowOnOpen()) {
            activeModal = ChangelogModal.createModal { ChangelogModal.markSeen() }
        }
    }

    private fun computeLayout() {
        val floatingReserve = if (isHeaderSearch) 0 else SEARCH_H + SEARCH_GAP
        panelW = min(width - 32, PANEL_MAX_W)
        panelH = min(height - 48 - floatingReserve, PANEL_MAX_H)
        panelX = (width - panelW) / 2
        panelY = (height - panelH) / 2 + floatingReserve / 2

        if (isTopbar) {
            sidebarW = 0
            contentX = panelX + 1
            contentY = panelY + TOPBAR_H
            contentW = panelW - 2
            contentH = panelH - TOPBAR_H - FOOTER_H
        } else {
            sidebarW = if (sidebarCollapsed) SIDEBAR_COLLAPSED_W else SIDEBAR_EXPANDED_W
            sidebarAnimW = sidebarW.toFloat()
            sidebarProgress = if (sidebarCollapsed) 0f else 1f
            contentX = panelX + sidebarW
            contentY = if (isHeaderSearch) panelY + HEADER_H else panelY + 1
            contentW = panelW - sidebarW
            contentH = panelH - FOOTER_H - (if (isHeaderSearch) HEADER_H else 1)
        }
    }

    private fun buildFooterButtons() {
        doneBtn = Button(
            x = panelX + panelW - 68, y = panelY + panelH - FOOTER_H + 8,
            w = 60, h = 20, label = Component.translatable("argon.button.done"),
            enabled = true, variant = ButtonVariant.DEFAULT
        ) { applyAndClose() }

        applyBtn = Button(
            x = panelX + panelW - 136, y = panelY + panelH - FOOTER_H + 8,
            w = 60, h = 20, label = Component.translatable("argon.button.apply"),
            enabled = hasChanges, variant = ButtonVariant.DEFAULT
        ) { applyChanges() }
        applyBtn.dirty = hasChanges && System.currentTimeMillis() >= applyFlashUntil
    }

    private fun buildSettingsBtn() {
        val label = Component.translatable("argon.page.settings")
        settingsBtn = Button(
            x = 0, y = 0, w = 60, h = TAB_HEIGHT,
            label = label, enabled = true,
            variant = ButtonVariant.TAB,
            icon = Icon.Texture(UIRenderer.SETTINGS_ICON, Colors.FOREGROUND_DIM)
        ) { navigateTo(createSettingsView()) }
    }

    private fun buildSearchBar() {
        val prevQuery = searchQuery
        searchBar = SearchWidget(
            x = panelX, y = panelY - SEARCH_H - SEARCH_GAP, w = panelW, h = SEARCH_H
        ) { query -> onSearch(query) }
        layoutSearchBar()
        searchBar?.init()
        if (prevQuery.isNotEmpty()) {
            searchQuery = prevQuery
            filteredGroups = OptionSearch.filter(pages, searchQuery)
        }
    }

    private fun layoutSearchBar() {
        val bar = searchBar ?: return
        if (isHeaderSearch) {
            val w = HEADER_SEARCH_W.coerceAtMost((panelW / 3).coerceAtLeast(80))
            bar.x = panelX + panelW - w - 8
            bar.y = panelY + ((if (isTopbar) TOPBAR_H else HEADER_H) - SEARCH_H) / 2
            bar.w = w
            bar.h = SEARCH_H
        } else {
            bar.x = panelX
            bar.y = panelY - SEARCH_H - SEARCH_GAP
            bar.w = panelW
            bar.h = SEARCH_H
        }
    }

    private fun buildTabs() {
        tabBtns.clear()
        for ((index, page) in pages.withIndex()) {
            val idx = index
            tabBtns.add(
                Button(
                    x = panelX + 6, y = 0, w = 0, h = TAB_HEIGHT,
                    label = page.name, enabled = true, selected = idx == activePage,
                    variant = ButtonVariant.TAB,
                    badge = page.badge,
                    icon = page.icon
                ) { switchPage(idx) }
            )
        }
        tabIndicatorInitialized = false
    }

    private fun buildCollapseBtn() {
        val btnSize = 16
        collapseBtn = Button(
            x = panelX + 6,
            y = panelY + panelH - FOOTER_H + (FOOTER_H - btnSize) / 2,
            w = btnSize, h = btnSize,
            label = collapseLabel(), enabled = true,
            variant = ButtonVariant.GHOST
        ) { toggleSidebar() }
    }

    private fun collapseLabel(): Component = Component.literal(if (sidebarCollapsed) "»" else "«")

    private fun toggleSidebar() {
        sidebarCollapsed = !sidebarCollapsed
        UiConfig.sidebarCollapsed = sidebarCollapsed
        UiConfig.save()
        collapseBtn.label = collapseLabel()
        SoundUtil.playClick()
    }

    private fun layoutControls() {
        layoutSearchBar()
        if (isTopbar) {
            layoutTopbarTabs()
        } else {
            layoutSidebarTabs()
        }
    }

    private fun layoutTopbarTabs() {
        val brandEndX = if (pageStack.canGoBack()) {
            panelX + 26 + UIRenderer.textWidth(pageStack.current().title)
        } else {
            panelX + 28 + UIRenderer.textWidth("Argon")
        }
        val startX = brandEndX + TOPBAR_DIVIDER_GAP + 1 + TOPBAR_DIVIDER_GAP
        val tabY = panelY + (TOPBAR_H - TAB_HEIGHT) / 2
        var curX = startX
        for (btn in tabBtns) {
            val w = UIRenderer.textWidth(btn.label) + 14 + (btn.badge?.let { it.width() + 4 } ?: 0)
            btn.x = curX
            btn.y = tabY
            btn.w = w
            btn.h = TAB_HEIGHT
            btn.iconOnlyProgress = 0f
            btn.variant = ButtonVariant.TAB
            curX += w + TOPBAR_TAB_GAP
        }

        val settingsIconW = if (settingsBtn.icon != null) 10 + 5 else 0
        val settingsW = UIRenderer.textWidth(settingsBtn.label) + 12 + settingsIconW
        val rightEdge = if (isHeaderSearch) {
            (searchBar?.x ?: (panelX + panelW - 10)) - (TOPBAR_DIVIDER_GAP + 1 + TOPBAR_DIVIDER_GAP - 4)
        } else {
            panelX + panelW - 10
        }
        settingsBtn.x = rightEdge - settingsW
        settingsBtn.y = tabY
        settingsBtn.w = settingsW
        settingsBtn.h = TAB_HEIGHT
        settingsBtn.iconOnlyProgress = 0f
        settingsBtn.iconRight = true
        settingsBtn.selected = false

        val activeBtn = tabBtns.getOrNull(activePage)
        if (activeBtn != null) {
            tabIndicatorTargetPos = activeBtn.x.toFloat()
            if (!tabIndicatorInitialized) {
                tabIndicatorPos = tabIndicatorTargetPos
                tabIndicatorInitialized = true
            }
        }
    }

    private fun layoutSidebarTabs() {
        val collapsedBtnW = SIDEBAR_COLLAPSED_W - 12
        val expandedBtnW = SIDEBAR_EXPANDED_W - 12
        val collapsedBtnH = collapsedBtnW
        val morphW = (collapsedBtnW + (expandedBtnW - collapsedBtnW) * sidebarProgress).toInt()
        val morphH = (collapsedBtnH + (TAB_HEIGHT - collapsedBtnH) * sidebarProgress).toInt()
        val tabStartY = panelY + HEADER_H + 4
        val iconOnlyP = 1f - sidebarProgress
        for ((i, btn) in tabBtns.withIndex()) {
            btn.x = panelX + 6
            btn.w = morphW
            btn.h = morphH
            btn.y = tabStartY + i * morphH
            btn.iconOnlyProgress = iconOnlyP
            btn.variant = ButtonVariant.TAB
        }

        settingsBtn.x = panelX + 6
        settingsBtn.w = morphW
        settingsBtn.h = morphH
        settingsBtn.y = panelY + panelH - FOOTER_H - morphH - 4
        settingsBtn.iconOnlyProgress = iconOnlyP
        settingsBtn.iconRight = true
        settingsBtn.selected = false

        val activeBtn = tabBtns.getOrNull(activePage)
        if (activeBtn != null) {
            tabIndicatorTargetPos = activeBtn.y.toFloat()
            if (!tabIndicatorInitialized) {
                tabIndicatorPos = tabIndicatorTargetPos
                tabIndicatorInitialized = true
            }
        }
    }

    private fun setupListeners() {
        for (page in pages) {
            for (option in page.getAllOptions()) {
                @Suppress("UNCHECKED_CAST")
                val opt = option as Option<Any>
                opt.control.setValueChangeListener { newValue ->
                    if (!opt.supportStatus.isSupported) return@setValueChangeListener
                    opt.setValue(newValue)
                    updateChanges()
                    val exp = opt.expandable
                    if (exp != null && newValue is Boolean) {
                        exp.state.setExpanded(newValue)
                        CollapseMemory.saveExpandable(opt)
                        recalcScroll()
                    }
                }
            }
        }
    }

    private fun updateChanges() {
        hasChanges = pageStack.allPages().any { it.hasChanges() }
        applyBtn.enabled = hasChanges
        applyBtn.dirty = hasChanges && System.currentTimeMillis() >= applyFlashUntil
    }

    private fun navigateTo(view: PageView) {
        pageStack.push(view)
        resetTransientScreenState()
        buildTabs()
        layoutControls()
        setupListeners()
        recalcScroll()
    }

    private fun navigateBack() {
        if (!pageStack.canGoBack()) return
        pageStack.pop()
        resetTransientScreenState()
        buildTabs()
        layoutControls()
        setupListeners()
        recalcScroll()
    }

    private fun switchPage(index: Int) {
        if (index == activePage) return
        val view = pageStack.current()
        view.pageScrolls[activePage] = scroll.scrollOffset to scroll.targetScroll
        activePage = index
        focusedOption = null
        OptionRenderer.clearHover()
        recalcScroll()
        val saved = view.pageScrolls[index]
        if (saved != null) {
            val clampedOffset = saved.first.coerceIn(0f, scroll.maxScroll.coerceAtLeast(0f))
            val clampedTarget = saved.second.coerceIn(0f, scroll.maxScroll.coerceAtLeast(0f))
            scroll.scrollOffset = clampedOffset
            scroll.targetScroll = clampedTarget
            scroll.killVelocity()
        } else {
            scroll.reset()
        }
        for ((i, btn) in tabBtns.withIndex()) btn.selected = i == activePage
        tabBtns.getOrNull(activePage)?.let {
            tabIndicatorTargetPos = if (isTopbar) it.x.toFloat() else it.y.toFloat()
        }
    }

    private fun resetTransientScreenState() {
        searchQuery = ""
        searchBar?.clear()
        filteredGroups = emptyList()
        focusedOption = null
        scroll.killVelocity()
        scroll.onMouseRelease()
        OptionRenderer.clearHover()
    }

    private fun createSettingsView(): PageView {
        val list = mutableListOf(
            AppearancePage.create { showResetConfirmModal() },
            AboutPage.create { activeModal = ChangelogModal.createModal() }
        )
        if (UiConfig.debugLogs) {
            list.add(
                TestPage.create(
                    showModal = { activeModal = it },
                    openSubPage = { navigateTo(it) }
                )
            )
        }
        return PageView(
            title = Component.translatable("argon.page.settings"),
            pages = list
        )
    }

    private fun onSearch(query: String) {
        searchQuery = query.lowercase()
        scroll.reset()
        OptionRenderer.clearHover()

        if (searchQuery.isEmpty()) {
            filteredGroups = emptyList()
            OptionSearch.resetStates(pages)
            recalcScroll()
            return
        }

        filteredGroups = OptionSearch.filter(pages, searchQuery)
        recalcScroll()
    }

    private fun activeGroups(): List<OptionGroup>? =
        if (searchQuery.isNotEmpty()) filteredGroups else pages.getOrNull(activePage)?.groups

    private fun recalcScroll() {
        val groups = activeGroups() ?: return
        scroll.maxScroll = OptionListWalker.calcMaxScroll(groups, contentH)
    }

    private fun tickTabIndicator() {
        val diff = tabIndicatorTargetPos - tabIndicatorPos
        if (diff * diff < 0.25f) tabIndicatorPos = tabIndicatorTargetPos
        else tabIndicatorPos += diff * TAB_INDICATOR_SPEED
    }

    private fun tickSidebar() {
        if (isTopbar) {
            layoutTopbarTabs()
            return
        }
        val target = if (sidebarCollapsed) SIDEBAR_COLLAPSED_W.toFloat() else SIDEBAR_EXPANDED_W.toFloat()
        val diff = target - sidebarAnimW
        if (diff * diff < 0.25f) sidebarAnimW = target
        else sidebarAnimW += diff * SIDEBAR_ANIM_SPEED

        sidebarProgress = ((sidebarAnimW - SIDEBAR_COLLAPSED_W) / (SIDEBAR_EXPANDED_W - SIDEBAR_COLLAPSED_W)).coerceIn(0f, 1f)
        val animW = sidebarAnimW.toInt()
        contentX = panelX + animW
        contentW = panelW - animW

        layoutSidebarTabs()
    }

    private fun tickExpandAnimations() {
        var anyAnimating = false
        for (page in pages) {
            page.groups.forEach { optionGroup ->
                optionGroup.collapsible?.state?.let { state ->
                    state.tick()
                    if (state.isAnimating) anyAnimating = true
                }
                for (option in optionGroup.options) {
                    option.expandable?.state?.let { state ->
                        state.tick()
                        if (state.isAnimating) anyAnimating = true
                    }
                    option.expandable?.children?.forEach { child ->
                        child.expandable?.state?.let { nested ->
                            nested.tick()
                            if (nested.isAnimating) anyAnimating = true
                        }
                    }
                }
            }
        }
        if (anyAnimating) recalcScroll()
    }

    //? if >=26.4 {
    override fun extractRenderState(graphics: GuiGraphicsExtractor) {
        val mouseX = graphics.mouseX()
        val mouseY = graphics.mouseY()
        renderScreen(graphics, mouseX, mouseY)
    }
    //?} else {
    /*override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        renderScreen(graphics, mouseX, mouseY)
    }
    *///?}

    private fun renderScreen(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        InputPoller.poll(mouseX.toDouble(), mouseY.toDouble(), inputCallbacks)
        tickExpandAnimations()
        scroll.tick()
        tickSidebar()

        drawBackground(graphics)
        if (isTopbar) {
            drawTopbar(graphics, mouseX, mouseY)
        } else {
            drawSidebar(graphics, mouseX, mouseY)
        }

        updateApplyButtonLabel()
        drawFooterStatus(graphics)
        applyBtn.render(graphics, mouseX, mouseY)
        doneBtn.render(graphics, mouseX, mouseY)
        searchBar?.render(graphics, mouseX, mouseY)

        val tooltipTarget = drawContent(graphics, mouseX, mouseY)
        drawOverlays(graphics, mouseX, mouseY, tooltipTarget)
        blurredThisFrame = false
    }

    override fun extractBlurredBackground(graphics: GuiGraphicsExtractor) {
        blurredThisFrame = false
        val mode = UiConfig.blurMode
        if (mode == "off") {
            ArgonBlurRenderer.clearPanelBounds()
            return
        }
        if (modalActive()) {
            return
        }
        if (mode == "vanilla") {
            ArgonBlurRenderer.clearPanelBounds()
            super.extractBlurredBackground(graphics)
            blurredThisFrame = true
            return
        }
        val scale = minecraft.window.guiScale.toDouble()
        ArgonBlurRenderer.setPanelBounds(panelX, panelY, panelW, panelH, scale, 2f)
        graphics.blurBeforeThisStratum()
        blurredThisFrame = true
    }

    private fun drawBackground(graphics: GuiGraphicsExtractor) {
        val mode = UiConfig.blurMode
        if (mode == "liquid_glass") {
            val scale = minecraft.window.guiScale.toDouble()
            ArgonBlurRenderer.setPanelBounds(panelX, panelY, panelW, panelH, scale, 2f)
            UIRenderer.drawPanelShadow(graphics, panelX, panelY, panelW, panelH)
            UIRenderer.fillCutRect(graphics, panelX, panelY, panelW, panelH, Colors.withAlpha(Colors.BACKGROUND_PANEL, 0.25f))
            UIRenderer.drawCutBorder(graphics, panelX, panelY, panelW, panelH, Colors.withAlpha(Colors.BORDER_LIGHT, 0.65f))
        } else if (mode == "gaussian") {
            val scale = minecraft.window.guiScale.toDouble()
            ArgonBlurRenderer.setPanelBounds(panelX, panelY, panelW, panelH, scale, 2f)
            UIRenderer.drawPanelShadow(graphics, panelX, panelY, panelW, panelH)
            UIRenderer.fillCutRect(graphics, panelX, panelY, panelW, panelH, Colors.BACKGROUND_PANEL)
            UIRenderer.drawCutBorder(graphics, panelX, panelY, panelW, panelH, Colors.BORDER_LIGHT)
        } else {
            UIRenderer.fill(graphics, 0, 0, width, height, Colors.BACKGROUND_OVERLAY)
            UIRenderer.drawPanelShadow(graphics, panelX, panelY, panelW, panelH)
            UIRenderer.fillCutRect(graphics, panelX, panelY, panelW, panelH, Colors.BACKGROUND_PANEL)
            UIRenderer.drawCutBorder(graphics, panelX, panelY, panelW, panelH, Colors.BORDER_LIGHT)
        }
        UIRenderer.drawHLine(graphics, panelX + 2, panelX + panelW - 2, panelY + 1, Colors.PANEL_HIGHLIGHT)
    }

    private fun drawTopbar(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        UIRenderer.fill(graphics, panelX + 2, panelY + 1, panelW - 4, 1, Colors.BACKGROUND_SIDEBAR)
        UIRenderer.fill(graphics, panelX + 1, panelY + 2, panelW - 2, TOPBAR_H - 3, Colors.BACKGROUND_SIDEBAR)
        UIRenderer.drawHLine(graphics, panelX + 2, panelX + panelW - 2, panelY + 1, Colors.PANEL_HIGHLIGHT)
        UIRenderer.drawHLine(graphics, panelX + 1, panelX + panelW - 1, panelY + TOPBAR_H - 1, Colors.DIVIDER)

        val headerTextY = UIRenderer.textCenterY(panelY, TOPBAR_H)
        val brandEndX = if (pageStack.canGoBack()) {
            backBtn.render(graphics, headerTextY, mouseX, mouseY)
            panelX + 26 + UIRenderer.textWidth(pageStack.current().title)
        } else {
            UIRenderer.drawTexture(graphics, UIRenderer.ICON_TEXTURE, panelX + 10, panelY + (TOPBAR_H - 14) / 2, 14, 14)
            UIRenderer.drawText(graphics, "Argon", panelX + 28, headerTextY, Colors.THEME)
            panelX + 28 + UIRenderer.textWidth("Argon")
        }

        val sepTop = panelY + 10
        val sepBottom = panelY + TOPBAR_H - 10
        UIRenderer.drawVLine(graphics, brandEndX + TOPBAR_DIVIDER_GAP, sepTop, sepBottom, Colors.TOPBAR_DIVIDER)

        tickTabIndicator()
        for (btn in tabBtns) btn.render(graphics, mouseX, mouseY)
        if (!pageStack.canGoBack()) {
            settingsBtn.render(graphics, mouseX, mouseY)
        }
        if (isHeaderSearch && !pageStack.canGoBack()) {
            val searchSepX = (searchBar?.x ?: (panelX + panelW - 10)) - 8
            UIRenderer.drawVLine(graphics, searchSepX, sepTop, sepBottom, Colors.TOPBAR_DIVIDER)
        }
        drawTopbarIndicator(graphics)

        UIRenderer.drawHLine(graphics, panelX + 1, panelX + panelW - 1, panelY + panelH - FOOTER_H, Colors.DIVIDER)
    }

    private fun drawTopbarIndicator(graphics: GuiGraphicsExtractor) {
        val activeBtn = tabBtns.getOrNull(activePage) ?: return
        val barX = tabIndicatorPos.toInt() + 4
        val barW = (activeBtn.w - 8).coerceAtLeast(8)
        UIRenderer.fill(graphics, barX, activeBtn.y + activeBtn.h - 2, barW, 2, Colors.ACCENT)
    }

    private fun drawSidebar(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val drawSidebarW = sidebarAnimW.toInt()
        UIRenderer.fill(graphics, panelX, panelY, drawSidebarW, panelH, Colors.BACKGROUND_SIDEBAR)
        UIRenderer.drawVLine(graphics, panelX + drawSidebarW - 1, panelY, panelY + panelH, Colors.DIVIDER)

        UIRenderer.withScissor(graphics, panelX, panelY, panelX + drawSidebarW, panelY + panelH) {
            val headerTextY = UIRenderer.textCenterY(panelY + 9, 14)

            if (pageStack.canGoBack()) {
                backBtn.render(graphics, headerTextY, mouseX, mouseY)
            } else {
                UIRenderer.drawTexture(graphics, UIRenderer.ICON_TEXTURE, panelX + 8, panelY + 9, 14, 14)
                if (sidebarProgress > 0.05f) {
                    UIRenderer.drawText(graphics, "Argon", panelX + 26, headerTextY, Colors.withAlpha(Colors.THEME, sidebarProgress))
                }
            }

            UIRenderer.drawHLine(graphics, panelX, panelX + drawSidebarW - 1, panelY + HEADER_H - 1, Colors.DIVIDER)

            tickTabIndicator()
            for (btn in tabBtns) btn.render(graphics, mouseX, mouseY)
            if (!pageStack.canGoBack()) {
                UIRenderer.drawHLine(graphics, panelX + 6, panelX + drawSidebarW - 7, settingsBtn.y - 4, Colors.DIVIDER)
                settingsBtn.render(graphics, mouseX, mouseY)
            }
            drawSidebarIndicator(graphics)
            collapseBtn.render(graphics, mouseX, mouseY)
        }

        if (isHeaderSearch) {
            UIRenderer.drawHLine(graphics, panelX + drawSidebarW, panelX + panelW, panelY + HEADER_H - 1, Colors.DIVIDER)
            val title = pages.getOrNull(activePage)?.name ?: pageStack.current().title
            UIRenderer.drawText(graphics, title, contentX + 10, UIRenderer.textCenterY(panelY, HEADER_H), Colors.FOREGROUND)
        }

        UIRenderer.drawHLine(graphics, panelX + drawSidebarW, panelX + panelW, panelY + panelH - FOOTER_H, Colors.DIVIDER)
    }

    private fun drawSidebarIndicator(graphics: GuiGraphicsExtractor) {
        if (tabBtns.isEmpty() || sidebarProgress <= SIDEBAR_MORPH_THRESHOLD) return
        val btnH = tabBtns[0].h
        val barX = panelX + 4
        val barW = 2
        val barH = btnH - 6
        val barY = tabIndicatorPos.toInt() + (btnH - barH) / 2
        UIRenderer.fill(graphics, barX, barY, barW, barH, Colors.ACCENT)
    }

    private fun drawContent(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int): Option<*>? {
        val groups = activeGroups() ?: return null

        if (searchQuery.isNotEmpty() && filteredGroups.isEmpty()) {
            val msg = Component.translatable("argon.search.no_results")
            UIRenderer.drawText(graphics, msg, contentX + (contentW - UIRenderer.textWidth(msg)) / 2, contentY + 20, Colors.FOREGROUND_DIM)
            return null
        }
        if (groups.isEmpty() || groups.all { it.options.isEmpty() }) {
            val msg = Component.translatable("argon.page.empty")
            UIRenderer.drawText(graphics, msg, contentX + (contentW - UIRenderer.textWidth(msg)) / 2, contentY + contentH / 3, Colors.FOREGROUND_DIM)
            return null
        }

        return renderGroups(graphics, groups, mouseX, mouseY)
    }

    private fun drawOverlays(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, tooltipTarget: Option<*>?) {
        scroll.renderScrollbar(graphics, contentX, contentY, contentW, contentH)
        UIRenderer.drawScrollEdgeFade(graphics, contentX, contentY, contentW, contentH, scroll.scrollOffset, scroll.maxScroll)
        Tooltip.renderForOption(graphics, tooltipTarget, mouseX, mouseY, width, height)

        if (hasChanges || Tooltip.hasActiveChangesTooltip()) {
            Tooltip.renderChanges(
                graphics, pageStack.allPages(),
                applyBtn.x, applyBtn.y, applyBtn.w, applyBtn.h,
                mouseX, mouseY, width, height
            )
        }

        activeModal?.let {
            if (it.isDismissed()) { activeModal = null; return }
            if (UiConfig.blurMode != "off" && !blurredThisFrame) {
                val b = it.bounds(width, height)
                if (ArgonBlurRenderer.isCustomModeActive()) {
                    val scale = minecraft.window.guiScale.toDouble()
                    ArgonBlurRenderer.setPanelBounds(b[0], b[1], b[2], b[3], scale, 2f)
                } else {
                    ArgonBlurRenderer.clearPanelBounds()
                }
                graphics.nextStratum()
                graphics.blurBeforeThisStratum()
                blurredThisFrame = true
            }
            it.render(graphics, width, height, mouseX, mouseY)
        }
    }

    private fun drawFooterStatus(graphics: GuiGraphicsExtractor) {
        if (!pendingRestart) return
        val baseX = if (isTopbar) panelX + 10 else contentX + 10
        val maxW = (applyBtn.x - baseX - 10).coerceAtLeast(0)
        if (maxW < 40) return
        val dotY = panelY + panelH - FOOTER_H + (FOOTER_H - 5) / 2
        UIRenderer.fillCutRect(graphics, baseX, dotY, 5, 5, Colors.WARNING)
        val label = UIRenderer.ellipsize(Component.translatable("argon.footer.restart_pending").string, maxW - 10)
        val textY = UIRenderer.textCenterY(panelY + panelH - FOOTER_H, FOOTER_H)
        UIRenderer.drawText(graphics, label, baseX + 10, textY, Colors.WARNING)
    }

    private fun updateApplyButtonLabel() {
        val flashing = System.currentTimeMillis() < applyFlashUntil
        val dirtyCount = if (hasChanges) pageStack.allPages().sumOf { p -> p.getAllOptions().count { it.hasChanged } } else 0
        applyBtn.dirty = hasChanges && !flashing
        if (flashing == lastApplyFlashState && dirtyCount == lastDirtyCount) return
        lastApplyFlashState = flashing
        lastDirtyCount = dirtyCount
        val label = when {
            flashing -> Component.translatable("argon.button.applied")
            dirtyCount > 0 -> Component.translatable("argon.button.apply_count", dirtyCount)
            else -> Component.translatable("argon.button.apply")
        }
        applyBtn.label = label
        val targetW = max(60, UIRenderer.textWidth(label) + 16)
        applyBtn.w = targetW
        applyBtn.x = doneBtn.x - 8 - targetW
    }

    private fun renderGroups(graphics: GuiGraphicsExtractor, groups: List<OptionGroup>, mouseX: Int, mouseY: Int): Option<*>? {
        val animActive = EntryAnimation.isActive()
        val rowH = OptionRenderer.optionHeight()
        var rowIndex = 0
        var tooltipTarget: Option<*>? = null
        val ctx = OptionRenderer.RowRenderContext(focusedOption, pendingRestart, searchQuery)

        UIRenderer.withScissor(graphics, contentX, contentY, contentX + contentW, contentY + contentH) {
            OptionDispatcher.walk(groups, contentY - scroll.scrollOffset.toInt(), contentX, contentW, object : OptionDispatcher.Visitor {
                override fun onHeader(name: Component, y: Int) {
                    val ri = rowIndex++
                    if (!isRowVisible(y, OptionRenderer.GROUP_HEADER_HEIGHT)) return
                    UIRenderer.drawText(graphics, name, contentX + 8, UIRenderer.textCenterY(y, OptionRenderer.GROUP_HEADER_HEIGHT), Colors.FOREGROUND_DIM)
                    if (animActive) applyEntryOverlay(graphics, ri, contentX + 4, y, contentW - 8, OptionRenderer.GROUP_HEADER_HEIGHT)
                }

                override fun onCollapsible(col: Collapsible, x: Int, y: Int, w: Int, summary: String?) {
                    val ri = rowIndex++
                    if (!isRowVisible(y, rowH)) return
                    OptionRenderer.renderCollapsible(graphics, col, x, y, w, rowH, mouseX, mouseY, summary)
                    if (animActive) applyEntryOverlay(graphics, ri, x, y, w, rowH)
                }

                override fun onRow(option: Option<*>, bounds: OptionDispatcher.RowBounds, kind: OptionDispatcher.RowKind, isChildOfCollapsible: Boolean) {
                    val ri = rowIndex++
                    val x = bounds.x
                    val y = bounds.y
                    val w = bounds.w
                    val itemH = if (option.isSubSection) OptionRenderer.SUB_SECTION_HEIGHT else rowH
                    val visTop = max(contentY, bounds.clipTop)
                    val visBottom = min(contentY + contentH, bounds.clipBottom)
                    if (visBottom <= visTop) return
                    if (y + itemH <= visTop || y >= visBottom) return

                    val needsClip = bounds.clipTop > contentY || bounds.clipBottom < contentY + contentH
                    val inClip = mouseY in visTop until visBottom
                    val rowMouseX = if (inClip) mouseX else -1
                    val rowMouseY = if (inClip) mouseY else -1
                    val shouldTint = kind != OptionDispatcher.RowKind.TopLevel || isChildOfCollapsible

                    if (needsClip) {
                        UIRenderer.withScissor(graphics, contentX, visTop, contentX + contentW, visBottom) {
                            if (shouldTint) {
                                UIRenderer.fill(graphics, contentX + 4, y, contentW - 8, itemH, OptionRenderer.COLLAPSIBLE_CHILD_TINT)
                            }
                            OptionRenderer.renderRow(graphics, option, ctx, x, y, w, itemH, rowMouseX, rowMouseY)
                            if (animActive) applyEntryOverlay(graphics, ri, x, y, w, itemH)
                        }
                    } else {
                        if (shouldTint) {
                            UIRenderer.fill(graphics, contentX + 4, y, contentW - 8, itemH, OptionRenderer.COLLAPSIBLE_CHILD_TINT)
                        }
                        OptionRenderer.renderRow(graphics, option, ctx, x, y, w, itemH, rowMouseX, rowMouseY)
                        if (animActive) applyEntryOverlay(graphics, ri, x, y, w, itemH)
                    }
                    if (!option.isSubSection && inClip && mouseX in x..(x + w) && mouseY in y..(y + itemH)) tooltipTarget = option
                }
            })
        }
        EntryAnimation.updateRowCount(rowIndex)
        return tooltipTarget
    }

    private fun isRowVisible(y: Int, rowH: Int): Boolean =
        y + rowH > contentY && y < contentY + contentH

    private fun applyEntryOverlay(graphics: GuiGraphicsExtractor, rowIndex: Int, x: Int, y: Int, w: Int, h: Int) {
        val alpha = EntryAnimation.rowAlpha(rowIndex)
        if (alpha >= 1f) return
        val overlayAlpha = ((1f - alpha) * 0.95f).coerceIn(0f, 1f)
        UIRenderer.fill(graphics, x, y, w, h, Colors.withAlpha(0x101010, overlayAlpha))
    }

    override fun shouldCloseOnEsc(): Boolean = false

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
        activeModal?.let {
            if (!it.isDismissed()) {
                return it.mouseScrolled(mouseX, mouseY, verticalAmount)
            }
            activeModal = null
        }
        if (mouseX >= contentX && mouseX < contentX + contentW && mouseY >= contentY && mouseY < contentY + contentH) {
            if (scroll.maxScroll <= 0f && scroll.scrollOffset <= 0.5f && scroll.targetScroll <= 0.5f) return true
            scroll.applyWheelImpulse(verticalAmount.toFloat())
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)
    }

    private fun handleMouseClick(mx: Double, my: Double, button: Int) {
        val imx = mx.toInt()
        val imy = my.toInt()
        val inNav = if (isTopbar) {
            imx >= panelX && imx < panelX + panelW && imy >= panelY && imy < panelY + TOPBAR_H
        } else {
            imx >= panelX && imx < panelX + sidebarAnimW.toInt() && imy >= panelY && imy < panelY + panelH
        }

        if (button == 0 && inNav && pageStack.canGoBack() && backBtn.hitTest(imx, imy)) {
            SoundUtil.playClick()
            navigateBack()
            return
        }
        if (searchBar?.mouseClick(mx, my, button) == true) return
        if (!isTopbar && inNav && collapseBtn.mouseClick(mx, my, button)) return
        if (inNav && !pageStack.canGoBack() && settingsBtn.mouseClick(mx, my, button)) return
        if (inNav) {
            for (btn in tabBtns) {
                if (btn.mouseClick(mx, my, button)) return
            }
        }
        if (applyBtn.mouseClick(mx, my, button)) return
        if (doneBtn.mouseClick(mx, my, button)) return

        if (button == 0 && scroll.onMouseDown(contentX, contentY, contentW, contentH, imx, imy)) {
            focusedOption = null
            return
        }

        if (button != 0 && button != 1) return

        val groups = activeGroups() ?: return
        val rowH = OptionRenderer.optionHeight()
        OptionDispatcher.walk(groups, contentY - scroll.scrollOffset.toInt(), contentX, contentW, object : OptionDispatcher.Visitor {
            override fun onCollapsible(col: Collapsible, x: Int, y: Int, w: Int, summary: String?) {
                if (imx in x until (x + w) && imy in y until (y + rowH) && isRowVisible(y, rowH)) {
                    SoundUtil.playClick()
                    col.toggle()
                    CollapseMemory.saveCollapsible(col)
                    recalcScroll()
                }
            }
            override fun onRow(option: Option<*>, bounds: OptionDispatcher.RowBounds, kind: OptionDispatcher.RowKind, isChildOfCollapsible: Boolean) {
                handleOptionClick(option, bounds, rowH, imx, imy, button)
            }
        })
    }

    private fun handleOptionClick(option: Option<*>, bounds: OptionDispatcher.RowBounds, rowH: Int, imx: Int, imy: Int, button: Int) {
        val x = bounds.x
        val y = bounds.y
        val w = bounds.w
        val itemH = if (option.isSubSection) OptionRenderer.SUB_SECTION_HEIGHT else rowH
        val visTop = max(contentY, bounds.clipTop)
        val visBottom = min(contentY + contentH, bounds.clipBottom)
        if (visBottom <= visTop) return
        if (imx !in x until (x + w)) return
        if (imy !in y until (y + itemH)) return
        if (imy !in visTop until visBottom) return
        if (!option.isEnabled || !option.supportStatus.isSupported) return

        if (option.isSubSection && option.expandable != null) {
            SoundUtil.playClick()
            option.expandable.state.toggle()
            CollapseMemory.saveExpandable(option)
            recalcScroll()
            return
        }

        if (button == 0 && option.isModifiedFromDefault) {
            val rb = OptionRenderer.resetButtonBounds(option, x, y, w, itemH)
            if (imx in rb[0] until (rb[0] + rb[2]) && imy in rb[1] until (rb[1] + rb[3])) {
                SoundUtil.playClick()
                option.resetToDefault()
                updateChanges()
                return
            }
        }

        @Suppress("UNCHECKED_CAST")
        val control = option.control as Control<Any>
        val controlClicked = control.mouseClick(x, y, w, itemH, imx, imy, button)
        if (controlClicked) {
            focusedOption = option
            InputPoller.isDragging = true
        } else if (option.expandable != null) {
            SoundUtil.playClick()
            option.expandable.state.toggle()
            CollapseMemory.saveExpandable(option)
            recalcScroll()
        } else {
            focusedOption = option
            InputPoller.isDragging = true
        }
    }

    private fun handleMouseDrag(mx: Int, my: Int, dx: Double, dy: Double) {
        if (scroll.onMouseDrag(my, contentX, contentY, contentW, contentH)) return
        val opt = focusedOption ?: return
        val groups = activeGroups() ?: return
        val rowH = OptionRenderer.optionHeight()
        val bounds = OptionDispatcher.findBounds(groups, contentY - scroll.scrollOffset.toInt(), contentX, contentW, opt) ?: return
        @Suppress("UNCHECKED_CAST")
        (opt.control as Control<Any>).mouseDrag(bounds.x, bounds.y, bounds.w, rowH, mx, my, dx, dy)
    }

    private fun handleMouseRelease(mx: Int, my: Int, button: Int) {
        scroll.onMouseRelease()
        for (btn in tabBtns) btn.mouseRelease()
        settingsBtn.mouseRelease()
        collapseBtn.mouseRelease()
        applyBtn.mouseRelease()
        doneBtn.mouseRelease()

        val opt = focusedOption ?: return
        val groups = activeGroups()
        val rowH = OptionRenderer.optionHeight()
        val bounds = if (groups != null) {
            OptionDispatcher.findBounds(groups, contentY - scroll.scrollOffset.toInt(), contentX, contentW, opt)
        } else null
        @Suppress("UNCHECKED_CAST")
        val control = opt.control as Control<Any>
        if (bounds != null) {
            control.mouseRelease(bounds.x, bounds.y, bounds.w, rowH, mx, my, button)
        } else {
            control.mouseRelease(0, 0, 0, 0, mx, my, button)
        }
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isEscape()) {
            activeModal?.let {
                it.keyPress(KeyCodes.ESCAPE)
                if (it.isDismissed()) activeModal = null
                return true
            }
            if (searchBar?.isFocused() == true) searchBar?.keyPress(KeyCodes.ESCAPE, 0, event.modifiers())
            else if (pageStack.canGoBack()) navigateBack()
            else if (hasChanges) showUnsavedChangesModal()
            else onClose()
            return true
        }
        if (modalActive()) return true

        val key = event.input()
        if (event.hasControlDownWithQuirk()) {
            when (key) {
                InputConstants.KEY_F -> {
                    if (searchBar?.isFocused() != true) {
                        searchBar?.focus()
                        return true
                    }
                }
                InputConstants.KEY_S -> {
                    if (hasChanges) applyChanges()
                    return true
                }
            }
        }

        val bar = searchBar
        if (bar != null && bar.isFocused()) {
            if (event.isSelectAll()) {
                bar.selectAll()
                return true
            }
            if (event.isCopy()) {
                val sel = bar.getSelectedText()
                if (sel.isNotEmpty()) Minecraft.getInstance().keyboardHandler.clipboard = sel
                return true
            }
            if (event.isCut()) {
                val cut = bar.cutSelection()
                if (cut.isNotEmpty()) Minecraft.getInstance().keyboardHandler.clipboard = cut
                return true
            }
            if (event.isPaste()) {
                bar.insertText(Minecraft.getInstance().keyboardHandler.clipboard)
                return true
            }
            if (bar.keyPress(key, 0, event.modifiers(), event.hasShiftDown())) return true
        }

        val opt = focusedOption
        if (opt != null) {
            @Suppress("UNCHECKED_CAST")
            if ((opt.control as Control<Any>).keyPress(key, 0, event.modifiers())) return true
        }
        return super.keyPressed(event)
    }

    override fun charTyped(event: CharacterEvent): Boolean {
        if (modalActive()) return false
        if (searchBar?.isFocused() == true) {
            val cp = event.codepoint()
            if (Character.isBmpCodePoint(cp)) {
                searchBar?.charTyped(cp.toChar(), 0)
            } else {
                for (c in Character.toChars(cp)) searchBar?.charTyped(c, 0)
            }
            return true
        }
        return super.charTyped(event)
    }

    private fun applyChanges() {
        val prevNav = activeNavStyle
        val prevSearch = activeSearchStyle
        val prevDebug = UiConfig.debugLogs

        val allPages = pageStack.allPages()
        val changedOptions = allPages.flatMap { it.getAllOptions() }.filter { it.hasChanged }
        val flags = changedOptions.flatMapTo(mutableSetOf()) { it.flags }
        val needsRestart = changedOptions.any { it.applyEffect == ApplyEffect.RESTART_GAME || OptionFlag.REQUIRES_GAME_RESTART in it.flags }
        val needsReload = changedOptions.any { it.applyEffect == ApplyEffect.RELOAD_CHUNKS } || OptionFlag.REQUIRES_RENDERER_RELOAD in flags

        for (page in allPages) page.applyAll()
        ConfigStore.saveAll()
        ConfigRegistry.saveAll()
        UiConfig.save()
        Colors.applyPreset(UiConfig.accentPreset)

        if (UiConfig.debugLogs != prevDebug && pageStack.canGoBack()) {
            val prevActive = activePage
            pageStack.pop()
            val refreshed = createSettingsView()
            pageStack.push(refreshed)
            activePage = prevActive.coerceIn(0, (refreshed.pages.size - 1).coerceAtLeast(0))
            buildTabs()
            layoutControls()
            setupListeners()
        }

        activeNavStyle = UiConfig.navStyle
        activeSearchStyle = UiConfig.searchStyle
        if (activeNavStyle != prevNav || activeSearchStyle != prevSearch) {
            tabIndicatorInitialized = false
            computeLayout()
            buildCollapseBtn()
            buildFooterButtons()
            layoutControls()
            searchBar?.init()
        }
        recalcScroll()

        if (needsRestart) {
            pendingRestart = true
            IconButton.pendingRestart = true
            ArgonToast.warning(
                Component.translatable("argon.toast.restart.title"),
                Component.translatable("argon.toast.restart.body"),
                ArgonToast.RESTART_TOKEN
            )
        }
        if (needsReload) ChunkReloadUtil.reloadVisible()
        hasChanges = false
        applyBtn.enabled = false
        applyBtn.dirty = false
        applyFlashUntil = System.currentTimeMillis() + APPLY_FLASH_MS
    }

    private fun showResetConfirmModal() {
        activeModal = Modal.builder()
            .title(Component.translatable("argon.modal.reset.title"))
            .titleColor(Colors.WARNING)
            .description(Component.translatable("argon.modal.reset.body"))
            .action(Component.translatable("argon.modal.cancel"), ButtonVariant.GHOST) { }
            .action(Component.translatable("argon.modal.reset.confirm"), ButtonVariant.DANGER) {
                var restartChanged = false
                var reloadChanged = false
                for (feature in FeatureRegistry.all()) {
                    if (feature.isEnabled() != feature.defaultVal()) {
                        if (feature.needsRestart()) restartChanged = true
                        if (feature.effect() == ApplyEffect.RELOAD_CHUNKS) reloadChanged = true
                    }
                    feature.reset()
                }
                ConfigRegistry.resetAll()
                ArgonFeatures.syncFromConfigs()
                ConfigStore.saveAll()
                ConfigRegistry.saveAll()
                for (page in pageStack.allPages()) {
                    for (opt in page.getAllOptions()) {
                        opt.refresh()
                        @Suppress("UNCHECKED_CAST")
                        (opt as Option<Any>).control.syncValue(opt.value)
                    }
                }
                if (restartChanged) {
                    pendingRestart = true
                    IconButton.pendingRestart = true
                    ArgonToast.warning(
                        Component.translatable("argon.toast.restart.title"),
                        Component.translatable("argon.toast.restart.body"),
                        ArgonToast.RESTART_TOKEN
                    )
                }
                if (reloadChanged) {
                    ChunkReloadUtil.reloadVisible()
                }
                hasChanges = false
                applyBtn.enabled = false
                applyBtn.dirty = false
                applyFlashUntil = System.currentTimeMillis() + APPLY_FLASH_MS
            }
            .dismissOnOutsideClick(false)
            .build()
    }

    private fun applyAndClose() {
        if (hasChanges) {
            showUnsavedChangesModal()
            return
        }
        closeWithoutConfirm()
    }

    private fun closeWithoutConfirm() {
        Colors.applyPreset(UiConfig.accentPreset)
        ArgonBlurRenderer.clearPanelBounds()
        Tooltip.reset()
        ScreenUtil.open(parent)
    }

    override fun onClose() {
        if (hasChanges) {
            showUnsavedChangesModal()
            return
        }
        closeWithoutConfirm()
    }

    private fun showUnsavedChangesModal() {
        activeModal = Modal.builder()
            .title(Component.translatable("argon.modal.unsaved.title"))
            .titleColor(Colors.WARNING)
            .description(Component.translatable("argon.modal.unsaved.body"))
            .action(Component.translatable("argon.modal.unsaved.discard"), ButtonVariant.DANGER) { closeWithoutConfirm() }
            .action(Component.translatable("argon.modal.unsaved.save_close"), ButtonVariant.DEFAULT) { applyChanges(); closeWithoutConfirm() }
            .dismissOnOutsideClick(false)
            .build()
    }

    private fun modalActive(): Boolean {
        val modal = activeModal ?: return false
        if (modal.isDismissed()) { activeModal = null; return false }
        return true
    }

    private val inputCallbacks = object : InputPoller.Callbacks {
        override fun onClick(mx: Double, my: Double, button: Int) {
            activeModal?.let {
                it.mouseClick(mx, my, button)
                if (it.isDismissed()) activeModal = null
                return
            }
            handleMouseClick(mx, my, button)
        }
        override fun onRelease(mx: Int, my: Int, button: Int) {
            activeModal?.let { it.mouseRelease(); return }
            handleMouseRelease(mx, my, button)
        }
        override fun onDrag(mx: Int, my: Int, dx: Double, dy: Double) {
            if (modalActive()) return
            handleMouseDrag(mx, my, dx, dy)
        }
    }
}
