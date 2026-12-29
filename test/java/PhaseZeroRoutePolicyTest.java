import com.example.a_nvr.PhaseZeroRoutePolicy;

public final class PhaseZeroRoutePolicyTest {
    public static void main(String[] args) {
        if (!PhaseZeroRoutePolicy.allowsCapture("WIFI_LAN")) throw new AssertionError("Wi-Fi blocked");
        if (PhaseZeroRoutePolicy.allowsCapture("PHONE_HOTSPOT")) throw new AssertionError("Hotspot admitted");
        if (PhaseZeroRoutePolicy.allowsCapture("ETHERNET")) throw new AssertionError("Ethernet admitted");
        if (PhaseZeroRoutePolicy.allowsCapture(null)) throw new AssertionError("Null admitted");
    }
}
