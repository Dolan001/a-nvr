import com.example.a_nvr.PhaseZeroStatePolicy;

public final class PhaseZeroStatePolicyTest {
    private static void equal(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        equal("IDLE", PhaseZeroStatePolicy.afterProcessRestart(null));
        equal("UNKNOWN", PhaseZeroStatePolicy.afterProcessRestart("unexpected data"));
        equal("INTERRUPTED", PhaseZeroStatePolicy.afterProcessRestart("QUEUED"));
        equal("INTERRUPTED", PhaseZeroStatePolicy.afterProcessRestart("CONNECTING"));
        equal("INTERRUPTED", PhaseZeroStatePolicy.afterProcessRestart("RUNNING_UNVERIFIED"));
        equal("INTERRUPTED", PhaseZeroStatePolicy.afterProcessRestart("STOPPING"));
        equal("CONTAINER_METADATA_OK",
            PhaseZeroStatePolicy.afterProcessRestart("CONTAINER_METADATA_OK"));
        equal("STOPPED", PhaseZeroStatePolicy.afterWorkerExit("STOPPING", true));
        equal("INTERRUPTED", PhaseZeroStatePolicy.afterWorkerExit("RUNNING_UNVERIFIED", false));
        equal("SHORT_CAPTURE", PhaseZeroStatePolicy.afterWorkerExit("SHORT_CAPTURE", false));
        equal("RUNNING_UNVERIFIED",
            PhaseZeroStatePolicy.whenServiceAbsent("RUNNING_UNVERIFIED", true));
        equal("INTERRUPTED",
            PhaseZeroStatePolicy.whenServiceAbsent("RUNNING_UNVERIFIED", false));
        equal("QUEUED", PhaseZeroStatePolicy.whenServiceAbsent("QUEUED", false));
        equal("CONTAINER_METADATA_OK",
            PhaseZeroStatePolicy.whenServiceAbsent("CONTAINER_METADATA_OK", false));
    }
}
