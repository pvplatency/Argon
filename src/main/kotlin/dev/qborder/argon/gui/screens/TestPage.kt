package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.ActionControl
import dev.qborder.argon.gui.options.CyclingControl
import dev.qborder.argon.gui.options.InfoControl
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import dev.qborder.argon.gui.options.SegmentedControl
import dev.qborder.argon.gui.options.SliderControl
import dev.qborder.argon.gui.options.SubPageControl
import dev.qborder.argon.gui.options.TickBoxControl
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.widgets.ArgonToast
import dev.qborder.argon.gui.widgets.Badge
import dev.qborder.argon.gui.widgets.ButtonVariant
import dev.qborder.argon.gui.widgets.Modal
import net.minecraft.network.chat.Component

object TestPage {

    private var toggleA = true
    private var toggleSlide = true
    private var toggleB = false
    private var sliderDefault = 50
    private var sliderBar = 75
    private var sliderPct = 50
    private var cycleIdx = 0
    private var expParent = true
    private var expChildA = true
    private var expChildB = false
    private val cycleOptions = listOf("Alpha", "Bravo", "Charlie", "Delta")

    private var entityCushions = true
    private var entityFrames = true
    private var entityArmorStands = false
    private var entityPaintings = true
    private var entityMinecarts = false

    private var beChests = true
    private var beSigns = false
    private var beBanners = false
    private var beShulkers = true

    private var ptMaster = true
    private var ptFlames = true
    private var ptSmoke = false
    private var ptRain = true

    private var gridCushions = true
    private var gridBoats = false
    private var gridMinecarts = true
    private var gridFrames = true
    private var gridPaintings = false
    private var gridArmorStands = true

    private var demoPreset = "Balanced"
    private var demoMaster = true
    private var demoDepth = 2
    private var demoChance = 25
    private var demoA = true
    private var demoB = false
    private var demoC = true
    private var demoD = false
    private var demoE = true
    private var demoF = false

    fun create(showModal: (Modal) -> Unit, openSubPage: (PageView) -> Unit = {}): OptionPage {
        return OptionPage.builder()
            .name(Component.translatable("argon.test.title"))
            .badge(Badge.dev())
            .group(buildNewComponentsPreviewGroup())
            .group(buildGroupingPreviewGroup(openSubPage))
            .group(buildAccordionPreviewGroup())
            .group(buildGridPreviewGroup())
            .group(buildTogglesGroup())
            .group(buildSlidersGroup())
            .group(buildBadgesGroup())
            .group(buildModalsGroup(showModal))
            .group(buildChangelogTestGroup(showModal))
            .group(buildToastsGroup())
            .build()
    }

    private fun buildNewComponentsPreviewGroup(): OptionGroup {
        val depthOpt = Option.builder<Int>()
            .id("test_demo_depth")
            .name(Component.literal("Depth"))
            .tooltip(Component.literal("Slider with reset button when changed from default (2)."))
            .control(SliderControl.of(demoDepth, 1, 4, 1))
            .binding({ demoDepth }, { demoDepth = it })
            .defaultValue(2)
            .build()

        val chanceOpt = Option.builder<Int>()
            .id("test_demo_chance")
            .name(Component.literal("Chance"))
            .tooltip(Component.literal("Slider with reset button when changed from default (0)."))
            .control(SliderControl.percentage(demoChance))
            .binding({ demoChance }, { demoChance = it })
            .defaultValue(0)
            .build()

        val modeOpt = Option.builder<String>()
            .id("test_demo_preset")
            .name(Component.literal("Mode"))
            .tooltip(Component.literal("Segmented bar for switching between options in one click."))
            .control(SegmentedControl.of(demoPreset, "Fast", "Balanced", "Quality") { picked ->
                when (picked) {
                    "Fast" -> {
                        demoDepth = 1
                        demoChance = 50
                    }
                    "Balanced" -> {
                        demoDepth = 2
                        demoChance = 0
                    }
                    "Quality" -> {
                        demoDepth = 4
                        demoChance = 0
                    }
                }
                depthOpt.setValue(demoDepth)
                depthOpt.control.syncValue(demoDepth)
                chanceOpt.setValue(demoChance)
                chanceOpt.control.syncValue(demoChance)
            })
            .binding({ demoPreset }, { demoPreset = it })
            .defaultValue("Balanced")
            .build()

        val basicSub = Option.subSection(
            "test_sub_basic",
            Component.literal("Basic Tweaks"),
            boolOpt("test_demo_a", "Option A", "First toggle inside 2-column sub-section.", { demoA }, { demoA = it }),
            boolOpt("test_demo_b", "Option B", "Second toggle inside 2-column sub-section.", { demoB }, { demoB = it }),
            boolOpt("test_demo_c", "Option C", "Third toggle inside 2-column sub-section.", { demoC }, { demoC = it }),
            boolOpt("test_demo_d", "Option D", "Fourth toggle inside 2-column sub-section.", { demoD }, { demoD = it }),
            defaultExpanded = true,
            columns = 2
        )

        val extraSub = Option.subSection(
            "test_sub_extra",
            Component.literal("Extra Tweaks"),
            boolOpt("test_demo_e", "Option E", "First toggle inside collapsed sub-section.", { demoE }, { demoE = it }),
            boolOpt("test_demo_f", "Option F", "Second toggle inside collapsed sub-section.", { demoF }, { demoF = it }),
            defaultExpanded = false,
            columns = 2
        )

        val combinedMaster = Option.builder<Boolean>()
            .id("test_demo_combined")
            .name(Component.literal("Combined Feature Demo"))
            .tooltip(Component.literal("Shows preset bar, nested sliders with reset buttons, collapsible sub-sections, and 2-column child grid."))
            .control(TickBoxControl.toggle(demoMaster))
            .binding({ demoMaster }, { demoMaster = it })
            .defaultValue(true)
            .badge(Badge.newFeature())
            .children(modeOpt, depthOpt, chanceOpt, basicSub, extraSub, defaultExpanded = true)
            .build()

        return OptionGroup.builder()
            .name(Component.literal("New Components Showcase"))
            .option(combinedMaster)
            .build()
    }

    private fun buildGroupingPreviewGroup(openSubPage: (PageView) -> Unit): OptionGroup {
        val ptChildFlames = boolOpt("test_pt_flames", "Flames", "Skip distant flame particles.", { ptFlames }, { ptFlames = it })
        val ptChildSmoke = boolOpt("test_pt_smoke", "Smoke", "Skip occluded smoke particles.", { ptSmoke }, { ptSmoke = it })
        val ptChildRain = boolOpt("test_pt_rain", "Rain", "Reduce rain splash density.", { ptRain }, { ptRain = it })

        return OptionGroup.builder()
            .name(Component.literal("Layout & Grouping"))
            .option(
                Option.builder<Boolean>()
                    .id("test_subpage_entities")
                    .name(Component.literal("Entities"))
                    .tooltip(Component.literal("Sub-page row: Cushions, Frames, Armor Stands, Paintings, Minecarts."))
                    .control(SubPageControl.of(
                        summary = {
                            val states = listOf(entityCushions, entityFrames, entityArmorStands, entityPaintings, entityMinecarts)
                            Component.literal("${states.count { it }}/${states.size} on")
                        },
                        onOpen = { openSubPage(buildEntitiesSubPage()) }
                    ))
                    .binding({ false }, { })
                    .badge(Badge.newFeature())
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_exp_particles")
                    .name(Component.literal("Particles"))
                    .tooltip(Component.literal("Expandable toggle with nested child options underneath."))
                    .control(TickBoxControl.toggle(ptMaster))
                    .binding({ ptMaster }, { ptMaster = it })
                    .children(ptChildFlames, ptChildSmoke, ptChildRain, defaultExpanded = false)
                    .build()
            )
            .build()
    }

    private fun buildEntitiesSubPage(): PageView {
        val group = OptionGroup.builder()
            .name(Component.literal("Entity Optimizations"))
            .option(boolOpt("sub_cushions", "Optimized Cushions", "Skip ticking and rendering idle seat cushions.", { entityCushions }, { entityCushions = it }))
            .option(boolOpt("sub_frames", "Item Frames", "Skip distant empty item frame entities.", { entityFrames }, { entityFrames = it }))
            .option(boolOpt("sub_armor_stands", "Armor Stands", "Freeze pose updates on static armor stands.", { entityArmorStands }, { entityArmorStands = it }))
            .option(boolOpt("sub_paintings", "Paintings", "Cache static painting quads and lighting.", { entityPaintings }, { entityPaintings = it }))
            .option(boolOpt("sub_minecarts", "Minecarts", "Throttle physics checks on parked minecarts.", { entityMinecarts }, { entityMinecarts = it }))
            .build()

        return PageView(
            title = Component.literal("Entities"),
            pages = listOf(
                OptionPage.builder()
                    .name(Component.literal("Entities"))
                    .group(group)
                    .build()
            )
        )
    }

    private fun buildAccordionPreviewGroup(): OptionGroup {
        return OptionGroup.builder()
            .name(Component.literal("Accordion Group"))
            .collapsible("test_accordion_be", Component.literal("Block Entities"), defaultExpanded = false)
            .option(boolOpt("acc_chests", "Chests", "Static baked model for closed chests.", { beChests }, { beChests = it }))
            .option(boolOpt("acc_signs", "Signs", "Skip distant sign text rendering.", { beSigns }, { beSigns = it }))
            .option(boolOpt("acc_banners", "Banners", "Disable distant banner wave animation.", { beBanners }, { beBanners = it }))
            .option(boolOpt("acc_shulkers", "Shulker Boxes", "Static baked model for closed shulkers.", { beShulkers }, { beShulkers = it }))
            .build()
    }

    private fun buildGridPreviewGroup(): OptionGroup {
        return OptionGroup.builder()
            .name(Component.literal("Compact Grid"))
            .columns(2)
            .option(boolOpt("grid_cushions", "Cushions", "Optimize seat cushion entities.", { gridCushions }, { gridCushions = it }))
            .option(boolOpt("grid_boats", "Boats", "Optimize parked boat entities.", { gridBoats }, { gridBoats = it }))
            .option(boolOpt("grid_minecarts", "Minecarts", "Optimize idle minecart entities.", { gridMinecarts }, { gridMinecarts = it }))
            .option(boolOpt("grid_frames", "Item Frames", "Optimize distant item frames.", { gridFrames }, { gridFrames = it }))
            .option(boolOpt("grid_paintings", "Paintings", "Optimize static paintings.", { gridPaintings }, { gridPaintings = it }))
            .option(boolOpt("grid_armor_stands", "Armor Stands", "Optimize static armor stands.", { gridArmorStands }, { gridArmorStands = it }))
            .build()
    }

    private fun boolOpt(id: String, name: String, desc: String, getter: () -> Boolean, setter: (Boolean) -> Unit): Option<Boolean> {
        return Option.builder<Boolean>()
            .id(id)
            .name(Component.literal(name))
            .tooltip(Component.literal(desc))
            .control(TickBoxControl.toggle(getter()))
            .binding(getter, setter)
            .build()
    }

    private fun buildTogglesGroup(): OptionGroup {
        val childA = Option.builder<Boolean>()
            .id("test_exp_child_a")
            .name(Component.translatable("argon.test.expandable.child_a"))
            .tooltip(Component.translatable("argon.test.expandable.child_a.desc"))
            .control(TickBoxControl.of(expChildA))
            .binding({ expChildA }, { expChildA = it })
            .build()

        val childB = Option.builder<Boolean>()
            .id("test_exp_child_b")
            .name(Component.translatable("argon.test.expandable.child_b"))
            .tooltip(Component.translatable("argon.test.expandable.child_b.desc"))
            .control(TickBoxControl.toggle(expChildB))
            .binding({ expChildB }, { expChildB = it })
            .build()

        return OptionGroup.builder()
            .name(Component.literal("Toggles & Expandables"))
            .option(
                Option.builder<Boolean>()
                    .id("test_tickbox")
                    .name(Component.translatable("argon.test.tickbox"))
                    .tooltip(Component.translatable("argon.test.tickbox.desc"))
                    .control(TickBoxControl.of(toggleA))
                    .binding({ toggleA }, { toggleA = it })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_toggle_switch")
                    .name(Component.translatable("argon.test.toggle_switch"))
                    .tooltip(Component.translatable("argon.test.toggle_switch.desc"))
                    .control(TickBoxControl.toggle(toggleSlide))
                    .binding({ toggleSlide }, { toggleSlide = it })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_tickbox_disabled")
                    .name(Component.translatable("argon.test.tickbox_disabled"))
                    .tooltip(Component.translatable("argon.test.tickbox_disabled.desc"))
                    .control(TickBoxControl.of(toggleB))
                    .binding({ toggleB }, { toggleB = it })
                    .enabled { false }
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_expandable")
                    .name(Component.translatable("argon.test.expandable"))
                    .tooltip(Component.translatable("argon.test.expandable.desc"))
                    .control(TickBoxControl.of(expParent))
                    .binding({ expParent }, { expParent = it })
                    .children(childA, childB, defaultExpanded = expParent)
                    .build()
            )
            .build()
    }

    private fun buildSlidersGroup(): OptionGroup {
        return OptionGroup.builder()
            .name(Component.literal("Sliders & Selection"))
            .option(
                Option.builder<Int>()
                    .id("test_slider")
                    .name(Component.translatable("argon.test.slider"))
                    .tooltip(Component.translatable("argon.test.slider.desc"))
                    .control(SliderControl.of(sliderDefault, 0, 100, 5))
                    .binding({ sliderDefault }, { sliderDefault = it })
                    .build()
            )
            .option(
                Option.builder<Int>()
                    .id("test_slider_bar")
                    .name(Component.translatable("argon.test.slider_bar"))
                    .tooltip(Component.translatable("argon.test.slider_bar.desc"))
                    .control(SliderControl.bar(sliderBar, 0, 100, 5))
                    .binding({ sliderBar }, { sliderBar = it })
                    .build()
            )
            .option(
                Option.builder<Int>()
                    .id("test_slider_pct")
                    .name(Component.translatable("argon.test.slider_pct"))
                    .tooltip(Component.translatable("argon.test.slider_pct.desc"))
                    .control(SliderControl.percentage(sliderPct))
                    .binding({ sliderPct }, { sliderPct = it })
                    .build()
            )
            .option(
                Option.builder<String>()
                    .id("test_cycling")
                    .name(Component.translatable("argon.test.cycling"))
                    .tooltip(Component.translatable("argon.test.cycling.desc"))
                    .control(CyclingControl.of(cycleOptions[cycleIdx], cycleOptions))
                    .binding({ cycleOptions[cycleIdx] }, { cycleIdx = cycleOptions.indexOf(it).coerceAtLeast(0) })
                    .build()
            )
            .build()
    }

    private fun buildBadgesGroup(): OptionGroup {
        return OptionGroup.builder()
            .name(Component.translatable("argon.test.group.badges"))
            .option(badgeRow("argon.test.badge.dev", "DEV Badge", Badge.dev()))
            .option(badgeRow("argon.test.badge.beta", "BETA Badge", Badge.beta()))
            .option(badgeRow("argon.test.badge.new", "NEW Badge", Badge.newFeature()))
            .option(badgeRow("argon.test.badge.exp", "EXP Badge", Badge.exp()))
            .option(badgeRow("argon.test.badge.error", "ERR Badge", Badge.error()))
            .option(badgeRow("argon.test.badge.custom", "Custom Badge", Badge.of("WIP", 0xFF8C96A4.toInt(), 0xFFC4CCD6.toInt())))
            .build()
    }

    private fun buildModalsGroup(showModal: (Modal) -> Unit): OptionGroup {
        return OptionGroup.builder()
            .name(Component.translatable("argon.test.group.modals"))
            .option(
                Option.builder<Boolean>()
                    .id("test_modal_info")
                    .name(Component.translatable("argon.test.modal.info"))
                    .tooltip(Component.translatable("argon.test.modal.info.desc"))
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(
                            Modal.info(
                                Component.translatable("argon.test.modal.info.title"),
                                Component.translatable("argon.test.modal.info.body")
                            )
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_modal_confirm")
                    .name(Component.translatable("argon.test.modal.confirm"))
                    .tooltip(Component.translatable("argon.test.modal.confirm.desc"))
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(
                            Modal.confirm(
                                Component.translatable("argon.test.modal.confirm.title"),
                                Component.translatable("argon.test.modal.confirm.body")
                            ) { }
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_modal_danger")
                    .name(Component.translatable("argon.test.modal.danger"))
                    .tooltip(Component.translatable("argon.test.modal.danger.desc"))
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(
                            Modal.danger(
                                Component.translatable("argon.test.modal.danger.title"),
                                Component.translatable("argon.test.modal.danger.body")
                            ) { }
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_modal_custom")
                    .name(Component.translatable("argon.test.modal.custom"))
                    .tooltip(Component.translatable("argon.test.modal.custom.desc"))
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(
                            Modal.builder()
                                .title(Component.translatable("argon.test.modal.custom.title"))
                                .titleColor(Colors.ACCENT)
                                .description(Component.translatable("argon.test.modal.custom.body"))
                                .descColor(Colors.FOREGROUND)
                                .width(320)
                                .action(Component.translatable("argon.modal.cancel"), ButtonVariant.GHOST) { }
                                .action(Component.literal("Action A"), ButtonVariant.DEFAULT) { }
                                .action(Component.literal("Action B"), ButtonVariant.DANGER) { }
                                .build()
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .build()
    }

    private fun buildChangelogTestGroup(showModal: (Modal) -> Unit): OptionGroup {
        return OptionGroup.builder()
            .name(Component.literal("Changelog Modals"))
            .option(
                Option.builder<Boolean>()
                    .id("test_changelog_live")
                    .name(Component.literal("What's New (Live)"))
                    .tooltip(Component.literal("Opens the real dynamic changelog populated from NEW-badged features."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(ChangelogModal.createModal())
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_changelog_mixed")
                    .name(Component.literal("Changelog Mixed (+/~/-)"))
                    .tooltip(Component.literal("Previews added green [+], modified orange-yellow [~], and removed red [-] rows."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(
                            Modal.changelog(
                                version = "1.2.0-dev",
                                entries = listOf(
                                    Modal.ChangelogEntry(
                                        Modal.ChangeKind.ADDED,
                                        Component.literal("Dropped Item Physics"),
                                        Component.literal("Tumbles dropped items and lays them flat on the ground on the GPU."),
                                        Badge.newFeature()
                                    ),
                                    Modal.ChangelogEntry(
                                        Modal.ChangeKind.MODIFIED,
                                        Component.literal("About Page Layout"),
                                        Component.literal("Shows active Graphics API, Java version, links, and only loaded mods."),
                                        Badge.beta()
                                    ),
                                    Modal.ChangelogEntry(
                                        Modal.ChangeKind.MODIFIED,
                                        Component.literal("Blur Radius Control"),
                                        Component.literal("Dims and locks the slider when backdrop blur is set to Off or Vanilla."),
                                        Badge.exp()
                                    ),
                                    Modal.ChangelogEntry(
                                        Modal.ChangeKind.REMOVED,
                                        Component.literal("Dead Apply Effect Branches"),
                                        Component.literal("Dropped unused indicator styles and kept the pill badge next to titles."),
                                        Badge.dev()
                                    )
                                )
                            )
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_changelog_scroll")
                    .name(Component.literal("Changelog Scrollable"))
                    .tooltip(Component.literal("Tests scissor clipping, scrollbar, and mouse wheel scrolling with 12 entries."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        val entries = (1..12).map { i ->
                            val kind = when (i % 3) {
                                1 -> Modal.ChangeKind.ADDED
                                2 -> Modal.ChangeKind.MODIFIED
                                else -> Modal.ChangeKind.REMOVED
                            }
                            val badge = when (i % 4) {
                                0 -> Badge.dev()
                                1 -> Badge.newFeature()
                                2 -> Badge.beta()
                                else -> Badge.exp()
                            }
                            Modal.ChangelogEntry(
                                kind = kind,
                                title = Component.literal("Sample Change Entry $i"),
                                description = Component.literal("Muted description text wrapping cleanly inside the custom changelog modal viewport."),
                                badge = badge
                            )
                        }
                        showModal(Modal.changelog(version = "2.0.0-scroll", entries = entries))
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_changelog_minimal")
                    .name(Component.literal("Changelog Minimal"))
                    .tooltip(Component.literal("Compact modal with short titles and no descriptions."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.translatable("argon.test.open")) {
                        showModal(
                            Modal.changelog(
                                version = "0.9.9",
                                subtitle = null,
                                entries = listOf(
                                    Modal.ChangelogEntry(Modal.ChangeKind.ADDED, Component.literal("Quick Support Copy")),
                                    Modal.ChangelogEntry(Modal.ChangeKind.MODIFIED, Component.literal("Apply Dirty Count Badge"))
                                )
                            )
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_changelog_reset_seen")
                    .name(Component.literal("Reset Seen Version"))
                    .tooltip(Component.literal("Clears last_seen_version so the automatic What's New modal triggers on next screen open."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.literal("Reset")) {
                        dev.qborder.argon.cfg.UiConfig.lastSeenVersion = ""
                        dev.qborder.argon.cfg.UiConfig.save()
                    })
                    .binding({ false }, { })
                    .build()
            )
            .build()
    }

    private fun buildToastsGroup(): OptionGroup {
        return OptionGroup.builder()
            .name(Component.literal("Toasts"))
            .option(
                Option.builder<Boolean>()
                    .id("test_toast_info")
                    .name(Component.literal("Info Toast"))
                    .tooltip(Component.literal("Shows an accent-colored info toast using the active theme."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.literal("Show")) {
                        ArgonToast.info(
                            Component.literal("Info Toast"),
                            Component.literal("Uses the active accent color and smooth cubic easing.")
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_toast_warning")
                    .name(Component.literal("Restart Warning Toast"))
                    .tooltip(Component.literal("Shows the deduplicated restart-required warning toast."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.literal("Show")) {
                        ArgonToast.warning(
                            Component.translatable("argon.toast.restart.title"),
                            Component.translatable("argon.toast.restart.body"),
                            ArgonToast.RESTART_TOKEN
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_toast_error")
                    .name(Component.literal("Error Toast"))
                    .tooltip(Component.literal("Shows a red error toast with wrapped body text."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.literal("Show")) {
                        ArgonToast.error(
                            Component.literal("Error Toast"),
                            Component.literal("Something failed and needs attention. Wrapping check across multiple lines.")
                        )
                    })
                    .binding({ false }, { })
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("test_toast_stack")
                    .name(Component.literal("Stack 3 Toasts"))
                    .tooltip(Component.literal("Fires info, warning, and error toasts together to check slot stacking."))
                    .badge(Badge.dev())
                    .control(ActionControl.of(Component.literal("Show")) {
                        ArgonToast.info(Component.literal("First Toast"), Component.literal("Top slot."))
                        ArgonToast.warning(Component.literal("Second Toast"), Component.literal("Middle slot."))
                        ArgonToast.error(Component.literal("Third Toast"), Component.literal("Bottom slot."))
                    })
                    .binding({ false }, { })
                    .build()
            )
            .build()
    }

    private fun badgeRow(nameKey: String, display: String, badge: Badge): Option<String> {
        return Option.builder<String>()
            .id(nameKey)
            .name(Component.translatable(nameKey))
            .control(InfoControl.of(display))
            .binding({ display }, { })
            .badge(badge)
            .build()
    }
}
