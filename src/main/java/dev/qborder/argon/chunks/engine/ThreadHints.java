package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Locale;

public final class ThreadHints {
    private static final int THREAD_POWER_THROTTLING = 3;
    private static final int THREAD_POWER_THROTTLING_CURRENT_VERSION = 1;
    private static final int THREAD_POWER_THROTTLING_EXECUTION_SPEED = 0x1;
    private static final int THREAD_PRIORITY_LOWEST = -2;
    private static final int THREAD_PRIORITY_BELOW_NORMAL = -1;
    private static final int THREAD_PRIORITY_NORMAL = 0;

    private static final String CLIENT_PRIO_MODE =
        System.getProperty("argon.worker_priority", "normal").trim().toLowerCase(Locale.ROOT);
    private static final int CLIENT_WIN_PRIO = resolveClientWinPrio();
    private static final int CLIENT_JAVA_PRIO = resolveClientJavaPrio();

    private static final int QOS_CLASS_USER_INITIATED = 0x19;
    private static final int QOS_CLASS_DEFAULT = 0x15;
    private static final int QOS_CLASS_UTILITY = 0x11;

    private static final String MODE_P_THEN_ANY = "p_then_any";
    private static final String MODE_P_THEN_E = "p_then_e";
    private static final String MODE_P_ALL = "p_all";
    private static final String MODE_HINT_ONLY = "hint_only";

    private static final String CLIENT_MODE_HYBRID_ECORE = "hybrid_ecore";
    private static final String CLIENT_MODE_ECO_QOS = "eco_qos";
    private static final String CLIENT_MODE_HYBRID_RESERVE = "hybrid_reserve";
    private static final String CLIENT_MODE_E_CORES = "e_cores";
    private static final String CLIENT_MODE_UNPINNED = "unpinned";

    private static final String P_CORE_MODE = resolvePCoreMode();
    private static final String CLIENT_WORKER_AFFINITY = resolveClientWorkerAffinity();

    private static final MethodHandle GET_CURRENT_THREAD;
    private static final MethodHandle SET_THREAD_INFO;
    private static final MethodHandle SET_THREAD_PRIO;
    private static final MethodHandle SET_THREAD_CPU_SETS;
    private static final boolean WIN_FFM_OK;
    private static final boolean WIN_PRIO_OK;
    private static final boolean WIN_CPU_SETS_OK;

    private static final MethodHandle SCHED_SETAFFINITY;
    private static final boolean LINUX_AFF_OK;

    private static final MethodHandle PTHREAD_SET_QOS;
    private static final boolean MAC_QOS_OK;

    static {
        MethodHandle getCur = null;
        MethodHandle setInfo = null;
        MethodHandle setPrio = null;
        MethodHandle setCpuSets = null;
        boolean winOk = false;
        boolean winPrioOk = false;
        boolean winCpuSetsOk = false;

        MethodHandle schedSetAff = null;
        boolean linuxOk = false;

        MethodHandle pthreadSetQos = null;
        boolean macOk = false;

        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            Linker linker = Linker.nativeLinker();
            if (os.startsWith("windows")) {
                SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
                MemorySegment symGet = kernel32.find("GetCurrentThread").orElse(null);
                MemorySegment symSet = kernel32.find("SetThreadInformation").orElse(null);
                MemorySegment symPrio = kernel32.find("SetThreadPriority").orElse(null);
                MemorySegment symCpuSets = kernel32.find("SetThreadSelectedCpuSets").orElse(null);
                if (symGet != null && symSet != null) {
                    getCur = linker.downcallHandle(symGet, FunctionDescriptor.of(ValueLayout.ADDRESS));
                    setInfo = linker.downcallHandle(
                        symSet,
                        FunctionDescriptor.of(
                            ValueLayout.JAVA_INT,
                            ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT,
                            ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT
                        )
                    );
                    winOk = true;
                }
                if (getCur != null && symPrio != null) {
                    setPrio = linker.downcallHandle(
                        symPrio,
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
                    );
                    winPrioOk = true;
                }
                if (getCur != null && symCpuSets != null) {
                    setCpuSets = linker.downcallHandle(
                        symCpuSets,
                        FunctionDescriptor.of(
                            ValueLayout.JAVA_INT,
                            ValueLayout.ADDRESS,
                            ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT
                        )
                    );
                    winCpuSetsOk = true;
                }
            } else if (os.startsWith("linux")) {
                SymbolLookup lookup = linker.defaultLookup();
                MemorySegment symAff = lookup.find("sched_setaffinity").orElse(null);
                if (symAff == null) {
                    SymbolLookup libc = SymbolLookup.libraryLookup("libc.so.6", Arena.global());
                    symAff = libc.find("sched_setaffinity").orElse(null);
                }
                if (symAff != null) {
                    schedSetAff = linker.downcallHandle(
                        symAff,
                        FunctionDescriptor.of(
                            ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS
                        )
                    );
                    linuxOk = true;
                }
            } else if (os.contains("mac") || os.contains("darwin")) {
                SymbolLookup lookup = linker.defaultLookup();
                MemorySegment symQos = lookup.find("pthread_set_qos_class_self_np").orElse(null);
                if (symQos == null) {
                    SymbolLookup libSystem = SymbolLookup.libraryLookup("libSystem.B.dylib", Arena.global());
                    symQos = libSystem.find("pthread_set_qos_class_self_np").orElse(null);
                }
                if (symQos != null) {
                    pthreadSetQos = linker.downcallHandle(
                        symQos,
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)
                    );
                    macOk = true;
                }
            }
        } catch (Throwable ignored) {
        }

        GET_CURRENT_THREAD = getCur;
        SET_THREAD_INFO = setInfo;
        SET_THREAD_PRIO = setPrio;
        SET_THREAD_CPU_SETS = setCpuSets;
        WIN_FFM_OK = winOk;
        WIN_PRIO_OK = winPrioOk;
        WIN_CPU_SETS_OK = winCpuSetsOk;

        SCHED_SETAFFINITY = schedSetAff;
        LINUX_AFF_OK = linuxOk;

        PTHREAD_SET_QOS = pthreadSetQos;
        MAC_QOS_OK = macOk;
    }

    private ThreadHints() {
    }

    private static int resolveClientWinPrio() {
        if ("normal".equals(CLIENT_PRIO_MODE)) {
            return THREAD_PRIORITY_NORMAL;
        }
        if ("lowest".equals(CLIENT_PRIO_MODE)) {
            return THREAD_PRIORITY_LOWEST;
        }
        return THREAD_PRIORITY_BELOW_NORMAL;
    }

    private static int resolveClientJavaPrio() {
        if ("normal".equals(CLIENT_PRIO_MODE)) {
            return Thread.NORM_PRIORITY;
        }
        if ("lowest".equals(CLIENT_PRIO_MODE)) {
            return Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 3);
        }
        return Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1);
    }

    public static int clientWorkerJavaPriority() {
        return CLIENT_JAVA_PRIO;
    }

    public static void preferHighPerfCurrentThread() {
        setPowerThrottling(0);
    }

    public static void enableClientBackgroundHint() {
        preferHighPerfCurrentThread();
        try {
            Thread.currentThread().setPriority(CLIENT_JAVA_PRIO);
        } catch (Throwable ignored) {
        }
        if (WIN_PRIO_OK) {
            setWinThreadPrio(CLIENT_WIN_PRIO);
        }
        if (MAC_QOS_OK && CLIENT_WIN_PRIO < THREAD_PRIORITY_NORMAL) {
            setMacQos(QOS_CLASS_UTILITY);
        }
    }

    private static String resolvePCoreMode() {
        String fallback = ChunkLoadConfig.isClientEnv() ? MODE_HINT_ONLY : MODE_P_THEN_ANY;
        String raw = System.getProperty("argon.p_core_mode", fallback);
        if (raw == null) {
            return fallback;
        }
        String mode = raw.trim().toLowerCase(Locale.ROOT);
        if (MODE_P_ALL.equals(mode) || MODE_P_THEN_ANY.equals(mode) || MODE_P_THEN_E.equals(mode) || MODE_HINT_ONLY.equals(mode)) {
            return mode;
        }
        return fallback;
    }

    private static String resolveClientWorkerAffinity() {
        String raw = System.getProperty("argon.worker_affinity", CLIENT_MODE_HYBRID_ECORE);
        if (raw == null) {
            return CLIENT_MODE_HYBRID_ECORE;
        }
        String mode = raw.trim().toLowerCase(Locale.ROOT);
        if (CLIENT_MODE_HYBRID_RESERVE.equals(mode)
            || CLIENT_MODE_HYBRID_ECORE.equals(mode)
            || CLIENT_MODE_ECO_QOS.equals(mode)
            || CLIENT_MODE_E_CORES.equals(mode)
            || CLIENT_MODE_UNPINNED.equals(mode)
            || MODE_P_THEN_ANY.equals(mode)) {
            return mode;
        }
        return CLIENT_MODE_HYBRID_ECORE;
    }

    public static void applyWorkerAffinity(int slotIdx, int totalWorkers) {
        if (ChunkLoadConfig.isClientEnv()) {
            enableClientBackgroundHint();
            if (CLIENT_MODE_ECO_QOS.equals(CLIENT_WORKER_AFFINITY)) {
                return;
            }
        } else {
            preferHighPerfCurrentThread();
        }
        CpuTopology topo = CpuTopology.get();
        if (!ChunkLoadConfig.preferPCores || !topo.isAvailable() || MODE_HINT_ONLY.equals(P_CORE_MODE)) {
            return;
        }
        if (ChunkLoadConfig.isClientEnv() && topo.isHybrid() && topo.eCoreCount() > 0) {
            if (CLIENT_MODE_HYBRID_ECORE.equals(CLIENT_WORKER_AFFINITY)) {
                if (topo.eCoreCount() >= 4 && slotIdx < topo.eCoreCount()) {
                    selectCpuIds(topo.eCoreIds(), QOS_CLASS_UTILITY);
                } else if (topo.eCoreCount() >= 4) {
                    int[] pPrimary = topo.pCorePrimaryIds();
                    int[] eIds = topo.eCoreIds();
                    int reservedP = Math.min(2, pPrimary.length);
                    int spillP = Math.max(0, pPrimary.length - reservedP);
                    int[] merged = new int[eIds.length + spillP];
                    System.arraycopy(eIds, 0, merged, 0, eIds.length);
                    if (spillP > 0) {
                        System.arraycopy(pPrimary, reservedP, merged, eIds.length, spillP);
                    }
                    selectCpuIds(merged, QOS_CLASS_UTILITY);
                } else {
                    clearCpuSelection(topo.allIds());
                }
                return;
            }
            if (CLIENT_MODE_E_CORES.equals(CLIENT_WORKER_AFFINITY)) {
                selectCpuIds(topo.eCoreIds(), QOS_CLASS_UTILITY);
                return;
            }
            if (CLIENT_MODE_UNPINNED.equals(CLIENT_WORKER_AFFINITY)) {
                clearCpuSelection(topo.allIds());
                return;
            }
            if (CLIENT_MODE_HYBRID_RESERVE.equals(CLIENT_WORKER_AFFINITY)) {
                int[] pPrimary = topo.pCorePrimaryIds();
                int[] pSmt = topo.pCoreSmtIds();
                int[] eIds = topo.eCoreIds();
                int reservedP = pPrimary.length >= 4 ? 2 : (pPrimary.length >= 2 ? 1 : 0);
                int spareP = Math.max(0, pPrimary.length - reservedP);
                int reservedSmt = Math.min(reservedP, pSmt.length);
                int spareSmt = Math.max(0, pSmt.length - reservedSmt);
                int physPool = spareP + eIds.length;
                if (slotIdx >= 0 && slotIdx < spareP) {
                    int[] arr = new int[spareP];
                    System.arraycopy(pPrimary, reservedP, arr, 0, spareP);
                    selectCpuIds(arr, QOS_CLASS_USER_INITIATED);
                } else if (slotIdx >= 0 && slotIdx < physPool) {
                    selectCpuIds(eIds, QOS_CLASS_UTILITY);
                } else if (slotIdx >= 0 && slotIdx < physPool + spareSmt) {
                    int[] arr = new int[spareP + spareSmt];
                    System.arraycopy(pPrimary, reservedP, arr, 0, spareP);
                    System.arraycopy(pSmt, reservedSmt, arr, spareP, spareSmt);
                    selectCpuIds(arr, QOS_CLASS_USER_INITIATED);
                } else {
                    clearCpuSelection(topo.allIds());
                }
                return;
            }
        }
        int pLimit = MODE_P_ALL.equals(P_CORE_MODE) ? topo.pCoreLogicalCount() : topo.pCoreCount();
        if (slotIdx >= 0 && slotIdx < pLimit) {
            selectCpuIds(topo.pCoreAllIds(), QOS_CLASS_USER_INITIATED);
        } else if (topo.eCoreCount() > 0 && slotIdx < pLimit + topo.eCoreCount()) {
            selectCpuIds(topo.eCoreIds(), QOS_CLASS_USER_INITIATED);
        } else {
            clearCpuSelection(topo.allIds());
        }
    }

    public static void preferPCoreCurrentThread() {
        preferHighPerfCurrentThread();
        if (ChunkLoadConfig.isClientEnv()
            && (CLIENT_MODE_ECO_QOS.equals(CLIENT_WORKER_AFFINITY)
            || CLIENT_MODE_UNPINNED.equals(CLIENT_WORKER_AFFINITY))) {
            return;
        }
        CpuTopology topo = CpuTopology.get();
        if (ChunkLoadConfig.preferPCores && topo.isHybrid() && !MODE_HINT_ONLY.equals(P_CORE_MODE)) {
            int[] pPrimary = topo.pCorePrimaryIds();
            int[] pSmt = topo.pCoreSmtIds();
            int[] ids;
            if (pPrimary.length >= 4) {
                int primKeep = pPrimary.length - 1;
                int smtStart = (pSmt.length == pPrimary.length) ? 1 : 0;
                int smtKeep = Math.max(0, pSmt.length - smtStart);
                ids = new int[primKeep + smtKeep];
                System.arraycopy(pPrimary, 1, ids, 0, primKeep);
                if (smtKeep > 0) {
                    System.arraycopy(pSmt, smtStart, ids, primKeep, smtKeep);
                }
            } else {
                ids = topo.pCoreAllIds();
            }
            selectCpuIds(ids.length > 0 ? ids : topo.pCoreAllIds(), QOS_CLASS_USER_INITIATED);
        }
    }

    private static void selectCpuIds(int[] ids, int macQos) {
        if (WIN_CPU_SETS_OK) {
            if (ids != null && ids.length > 0) {
                setWinCpuSets(ids);
            }
            return;
        }
        if (LINUX_AFF_OK) {
            if (ids != null && ids.length > 0) {
                setLinuxAffinity(ids);
            }
            return;
        }
        if (MAC_QOS_OK) {
            setMacQos(macQos);
        }
    }

    private static void clearCpuSelection(int[] allIds) {
        if (WIN_CPU_SETS_OK) {
            try {
                MemorySegment hThread = (MemorySegment) GET_CURRENT_THREAD.invokeExact();
                int ignored = (int) SET_THREAD_CPU_SETS.invokeExact(hThread, MemorySegment.NULL, 0);
                if (ignored == Integer.MIN_VALUE) {
                    return;
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        if (LINUX_AFF_OK) {
            if (allIds != null && allIds.length > 0) {
                setLinuxAffinity(allIds);
            }
            return;
        }
        if (MAC_QOS_OK) {
            setMacQos(QOS_CLASS_DEFAULT);
        }
    }

    private static void setWinCpuSets(int[] cpuSetIds) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment hThread = (MemorySegment) GET_CURRENT_THREAD.invokeExact();
            MemorySegment seg = arena.allocate(ValueLayout.JAVA_INT, cpuSetIds.length);
            for (int i = 0; i < cpuSetIds.length; i++) {
                seg.setAtIndex(ValueLayout.JAVA_INT, i, cpuSetIds[i]);
            }
            int ignored = (int) SET_THREAD_CPU_SETS.invokeExact(hThread, seg, cpuSetIds.length);
            if (ignored == Integer.MIN_VALUE) {
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setLinuxAffinity(int[] cpuIds) {
        try (Arena arena = Arena.ofConfined()) {
            int maxCpu = 0;
            for (int cpu : cpuIds) {
                if (cpu > maxCpu) {
                    maxCpu = cpu;
                }
            }
            int numLongs = Math.max(16, (maxCpu / 64) + 1);
            long bytes = (long) numLongs * 8L;
            MemorySegment mask = arena.allocate(bytes, 8L);
            for (int i = 0; i < numLongs; i++) {
                mask.setAtIndex(ValueLayout.JAVA_LONG, i, 0L);
            }
            for (int cpu : cpuIds) {
                if (cpu >= 0) {
                    int idx = cpu / 64;
                    long bit = 1L << (cpu % 64);
                    long cur = mask.getAtIndex(ValueLayout.JAVA_LONG, idx);
                    mask.setAtIndex(ValueLayout.JAVA_LONG, idx, cur | bit);
                }
            }
            int ignored = (int) SCHED_SETAFFINITY.invokeExact(0, bytes, mask);
            if (ignored == Integer.MIN_VALUE) {
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setMacQos(int qosClass) {
        try {
            int ignored = (int) PTHREAD_SET_QOS.invokeExact(qosClass, 0);
            if (ignored == Integer.MIN_VALUE) {
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setWinThreadPrio(int prio) {
        if (!WIN_PRIO_OK) {
            return;
        }
        try {
            MemorySegment hThread = (MemorySegment) GET_CURRENT_THREAD.invokeExact();
            int ignored = (int) SET_THREAD_PRIO.invokeExact(hThread, prio);
            if (ignored == Integer.MIN_VALUE) {
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setPowerThrottling(int stateMask) {
        if (!WIN_FFM_OK) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment hThread = (MemorySegment) GET_CURRENT_THREAD.invokeExact();
            MemorySegment st = arena.allocate(12L, 4L);
            st.set(ValueLayout.JAVA_INT, 0L, THREAD_POWER_THROTTLING_CURRENT_VERSION);
            st.set(ValueLayout.JAVA_INT, 4L, THREAD_POWER_THROTTLING_EXECUTION_SPEED);
            st.set(ValueLayout.JAVA_INT, 8L, stateMask);
            int ignored = (int) SET_THREAD_INFO.invokeExact(hThread, THREAD_POWER_THROTTLING, st, 12);
            if (ignored == Integer.MIN_VALUE) {
                return;
            }
        } catch (Throwable ignored) {
        }
    }
}
