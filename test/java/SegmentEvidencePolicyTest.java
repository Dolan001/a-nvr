import com.example.a_nvr.SegmentEvidencePolicy;

public final class SegmentEvidencePolicyTest {
    private static void reject(int result, long[] stats, long bytes) {
        if (SegmentEvidencePolicy.plausibleThirtySecondSegment(result, stats, bytes))
            throw new AssertionError("Unverified segment accepted");
    }

    public static void main(String[] args) {
        long[] valid = {1_800_000_000_000L, 1_800_000_030_000L, 29_000_000L, 500};
        if (!SegmentEvidencePolicy.plausibleThirtySecondSegment(0, valid, 8_000_000))
            throw new AssertionError("Plausible packet evidence rejected");
        reject(-9, valid, 8_000_000);
        reject(0, valid, 0);
        reject(0, new long[] {valid[0], valid[1], 5_000_000, 500}, 8_000_000);
        reject(0, new long[] {valid[1], valid[0], valid[2], 500}, 8_000_000);
        reject(0, new long[] {valid[0], valid[1], valid[2], 0}, 8_000_000);
        reject(0, new long[] {valid[0], valid[1], valid[2]}, 8_000_000);
        long[] rotated = {valid[0], valid[1], valid[2], 500, 0, 29_000_000};
        if (!SegmentEvidencePolicy.plausibleContinuousSegment(0, rotated, 8_000_000, 30))
            throw new AssertionError("Continuous rotation rejected");
        if (!SegmentEvidencePolicy.plausibleContinuousSegment(1,
                new long[] {valid[0], valid[0] + 2_000, 1_500_000, 30, 0, 1_500_000},
                100_000, 30)) throw new AssertionError("Valid stopped tail rejected");
        if (SegmentEvidencePolicy.plausibleContinuousSegment(0,
                new long[] {valid[0], valid[0] + 2_000, 1_500_000, 30, 0, 1_500_000},
                100_000, 30)) throw new AssertionError("Short rotation accepted");
        if (SegmentEvidencePolicy.plausibleContinuousSegment(-7, rotated, 8_000_000, 30))
            throw new AssertionError("Failed native write accepted");
        if (SegmentEvidencePolicy.plausibleContinuousSegment(0, rotated, 8_000_000, 60))
            throw new AssertionError("30-second source span accepted for 60-second rotation");
    }
}
