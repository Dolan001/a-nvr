import com.example.a_nvr.RecorderPolicyRules;

public final class RecorderPolicyRulesTest {
    public static void main(String[] args) {
        long gib = 1024L * 1024 * 1024;
        if (!RecorderPolicyRules.valid(60, 2 * gib, 2 * gib, null))
            throw new AssertionError("Valid policy rejected");
        if (!RecorderPolicyRules.valid(300, 20 * gib, 5 * gib, 14))
            throw new AssertionError("Maximum policy rejected");
        if (RecorderPolicyRules.valid(31, gib, 2 * gib, null) ||
            RecorderPolicyRules.valid(60, gib / 4, 2 * gib, null) ||
            RecorderPolicyRules.valid(60, gib, gib, null) ||
            RecorderPolicyRules.valid(60, gib, 2 * gib, 2))
            throw new AssertionError("Unsafe policy accepted");
        if (RecorderPolicyRules.defaultReserveBytes(20 * gib) != 2 * gib ||
            RecorderPolicyRules.defaultReserveBytes(100 * gib) != 5 * gib ||
            RecorderPolicyRules.defaultQuotaBytes(25 * gib, 5 * gib) != 10 * gib ||
            RecorderPolicyRules.defaultQuotaBytes(100 * gib, 5 * gib) != 20 * gib ||
            RecorderPolicyRules.defaultQuotaBytes(6 * gib, 5 * gib) != 0)
            throw new AssertionError("Unsafe default quota or reserve");
    }
}
