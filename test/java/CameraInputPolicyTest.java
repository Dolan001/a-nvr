import com.example.a_nvr.CameraInputPolicy;

public final class CameraInputPolicyTest {
    public static void main(String[] args) {
        if (!CameraInputPolicy.savedCamera("Imou", "192.168.0.25", 554,
                "/cam/realmonitor?channel=1&subtype=0", "device", "synthetic"))
            throw new AssertionError("Valid local camera rejected");
        for (String host : new String[] {"8.8.8.8", "192.168.0.001", "example.com",
                "192.168.0.1@public", "192.168.0.256", "127.0.0.1"}) {
            if (CameraInputPolicy.privateIpv4(host)) throw new AssertionError("Unsafe host accepted");
        }
        if (CameraInputPolicy.savedCamera("Imou", "192.168.0.25", 554,
                "/cam/realmonitor#fragment", "device", "synthetic"))
            throw new AssertionError("Fragment accepted");
        if (CameraInputPolicy.savedCamera("Imou", "192.168.0.25", 554,
                "/cam/realmonitor", "device", ""))
            throw new AssertionError("Missing password accepted");
        if (!CameraInputPolicy.previewPath("/cam/realmonitor?channel=1&subtype=1") ||
            CameraInputPolicy.previewPath("rtsp://192.168.0.25/stream") ||
            CameraInputPolicy.previewPath("/stream#fragment") ||
            CameraInputPolicy.previewPath("/stream\nnext"))
            throw new AssertionError("Preview path validation failed");
        if (!CameraInputPolicy.validName("Renamed camera") ||
            CameraInputPolicy.validName(" ") ||
            CameraInputPolicy.validName("Bad\nname"))
            throw new AssertionError("Camera rename validation failed");
    }
}
