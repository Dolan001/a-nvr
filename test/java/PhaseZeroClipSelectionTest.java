import com.example.a_nvr.PhaseZeroClipSelection;

public final class PhaseZeroClipSelectionTest {
    private static final String NAME = "123e4567-e89b-12d3-a456-426614174000.mkv.part";

    public static void main(String[] args) {
        if (!NAME.equals(PhaseZeroClipSelection.playableName("CONTAINER_METADATA_OK", NAME)))
            throw new AssertionError("verified clip missing");
        for (String state : new String[] {"RUNNING_UNVERIFIED", "SHORT_CAPTURE", "INTERRUPTED", "STOPPED"}) {
            if (PhaseZeroClipSelection.playableName(state, NAME) != null)
                throw new AssertionError("unverified state admitted");
        }
        for (String name : new String[] {"../" + NAME, "other.mkv.part", NAME + "/other", ""}) {
            if (PhaseZeroClipSelection.playableName("CONTAINER_METADATA_OK", name) != null)
                throw new AssertionError("unsafe name admitted");
        }
        if (PhaseZeroClipSelection.playableName("CONTAINER_METADATA_OK", null) != null)
            throw new AssertionError("missing name admitted");
    }
}
