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
    }
}
