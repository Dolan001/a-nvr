import com.example.a_nvr.PhaseZeroIpv4Subnet;

public final class PhaseZeroIpv4SubnetTest {
    private static byte[] ip(int a, int b, int c, int d) {
        return new byte[]{(byte)a, (byte)b, (byte)c, (byte)d};
    }

    private static void check(boolean expected, boolean actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected);
    }

    public static void main(String[] args) {
        check(true, PhaseZeroIpv4Subnet.matches(ip(192,168,43,1), ip(192,168,43,20), 24));
        check(false, PhaseZeroIpv4Subnet.matches(ip(192,168,43,1), ip(192,168,44,20), 24));
        check(true, PhaseZeroIpv4Subnet.matches(ip(172,20,4,1), ip(172,20,5,4), 23));
        check(false, PhaseZeroIpv4Subnet.matches(ip(172,20,4,1), ip(172,20,6,4), 23));
        check(false, PhaseZeroIpv4Subnet.matches(ip(192,168,43,1), ip(192,168,43,20), 31));
    }
}
