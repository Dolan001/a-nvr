import com.example.a_nvr.MediaLeaseRegistry;

public final class MediaLeaseRegistryTest {
    public static void main(String[] args) {
        String id = "synthetic-segment";
        if (MediaLeaseRegistry.leased(id)) throw new AssertionError("Unexpected lease");
        MediaLeaseRegistry.acquire(id);
        MediaLeaseRegistry.acquire(id);
        MediaLeaseRegistry.release(id);
        if (!MediaLeaseRegistry.leased(id)) throw new AssertionError("Lease dropped early");
        MediaLeaseRegistry.release(id);
        if (MediaLeaseRegistry.leased(id)) throw new AssertionError("Lease retained");
    }
}
