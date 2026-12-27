package dev.qborder.argon.pack;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public interface IndexedZipPack {
    void argon$setZipIndex(TreeSet<String> fileTree, Map<String, Set<String>> namespaces);
}
