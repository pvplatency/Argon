package dev.qborder.argon.pack;

import dev.qborder.argon.mixin.pack.FilePackResourcesAccessor;
import dev.qborder.argon.mixin.pack.SharedZipFileAccessAccessor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import dev.qborder.argon.cfg.ArgonLog;
//? if >=26.3 {
import net.minecraft.server.packs.OverlayedPackResources;
//?} else {
/*import net.minecraft.server.packs.CompositePackResources;
*///?}

public final class ZipPackTreeBuilder {
    private static final Field ZIP_ACCESS_FIELD = findField(FilePackResources.class, "zipFileAccess");
    //? if >=26.3 {
    private static final Field PACK_STACK_FIELD = findField(OverlayedPackResources.class, "packResourcesStack");
    //?} else {
    /*private static final Field PACK_STACK_FIELD = findField(CompositePackResources.class, "packResourcesStack");
    *///?}

    private ZipPackTreeBuilder() {
    }

    private static Field findField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            ArgonLog.warn("missing field {}.{}", owner.getSimpleName(), name);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static void indexOpened(List<PackResources> opened) {
        if (!PackConfig.isZipIndexActive() || opened == null || opened.isEmpty() || ZIP_ACCESS_FIELD == null) {
            return;
        }
        List<PackResources> filePacks = new ArrayList<>();
        for (PackResources pack : opened) {
            if (pack instanceof FilePackResources) {
                filePacks.add(pack);
            //? if >=26.3 {
            } else if (pack instanceof OverlayedPackResources && PACK_STACK_FIELD != null) {
            //?} else {
            /*} else if (pack instanceof CompositePackResources && PACK_STACK_FIELD != null) {
            *///?}
                try {
                    Object stackObj = PACK_STACK_FIELD.get(pack);
                    if (stackObj instanceof List<?> stack) {
                        for (Object entry : stack) {
                            if (entry instanceof FilePackResources filePack) {
                                filePacks.add(filePack);
                            }
                        }
                    }
                } catch (IllegalAccessException e) {
                    ArgonLog.warn("failed reading pack stack: {}", e.getMessage());
                }
            }
        }
        if (filePacks.isEmpty()) {
            return;
        }
        try {
            Object zipAccess = ZIP_ACCESS_FIELD.get(filePacks.getFirst());
            if (zipAccess instanceof SharedZipFileAccessAccessor accessor) {
                buildTrees(accessor.argon$getOrCreateZipFile(), filePacks);
            }
        } catch (IllegalAccessException e) {
            ArgonLog.warn("failed reading zipFileAccess: {}", e.getMessage());
        }
    }

    public static void buildTrees(ZipFile zipFile, List<PackResources> packs) {
        if (zipFile == null || !PackConfig.isZipIndexActive()) {
            return;
        }
        Map<String, PackResources> packsByPrefix = new HashMap<>(packs.size());
        for (PackResources pack : packs) {
            if (pack instanceof FilePackResourcesAccessor accessor) {
                packsByPrefix.put(accessor.argon$getPrefix(), pack);
            }
        }
        if (packsByPrefix.isEmpty()) {
            return;
        }

        Map<String, TreeSet<String>> trees = new HashMap<>();
        Map<String, Map<String, Set<String>>> namespacesByPrefix = new HashMap<>();
        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) {
                continue;
            }
            String path = entry.getName();
            String[] parts = path.split("/");
            if (parts.length == 0) {
                continue;
            }
            boolean isOverlay = packsByPrefix.containsKey(parts[0]);
            String prefix;
            String type;
            String namespace;
            if (isOverlay && parts.length >= 3) {
                prefix = parts[0];
                type = parts[1];
                namespace = parts[2];
            } else if (!isOverlay && parts.length >= 2) {
                prefix = "";
                type = parts[0];
                namespace = parts[1];
            } else {
                continue;
            }

            if (Identifier.isValidNamespace(namespace)) {
                namespacesByPrefix
                    .computeIfAbsent(prefix, key -> new HashMap<>())
                    .computeIfAbsent(type, key -> new HashSet<>())
                    .add(namespace);
            } else {
                ArgonLog.warn("ignored invalid namespace {} in pack {}", namespace, zipFile.getName());
            }
            trees.computeIfAbsent(prefix, key -> new TreeSet<>()).add(path);
        }

        packsByPrefix.forEach((prefix, pack) -> {
            if (pack instanceof IndexedZipPack indexed) {
                indexed.argon$setZipIndex(
                    trees.getOrDefault(prefix, new TreeSet<>()),
                    namespacesByPrefix.getOrDefault(prefix, new HashMap<>())
                );
            }
        });
    }
}
