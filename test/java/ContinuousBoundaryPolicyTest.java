import com.example.a_nvr.ContinuousBoundaryPolicy;

public final class ContinuousBoundaryPolicyTest {
    public static void main(String[] args) {
        long end = 1_800_000_000_000L;
        if (ContinuousBoundaryPolicy.hasGap(false, end, end + 250, 30_000_000, 30_033_000))
            throw new AssertionError("Keyframe rotation was misclassified as a gap");
        if (!ContinuousBoundaryPolicy.hasGap(true, end, end + 2_000,
                Long.MIN_VALUE, Long.MIN_VALUE))
            throw new AssertionError("Reconnect outage was hidden");
        if (!ContinuousBoundaryPolicy.hasGap(false, end, end + 2_000,
                30_000_000, 31_000_000))
            throw new AssertionError("Source timestamp discontinuity was hidden");
        if (ContinuousBoundaryPolicy.hasGap(false, end, end - 100,
                30_000_000, 31_000_000))
            throw new AssertionError("Invalid wall-clock interval became a gap");
    }
}
