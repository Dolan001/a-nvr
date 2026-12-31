import com.example.a_nvr.OwnedMediaPathPolicy;

public final class OwnedMediaPathPolicyTest {
    public static void main(String[] args) {
        String camera = "123e4567-e89b-12d3-a456-426614174000";
        String other = "123e4567-e89b-12d3-a456-426614174001";
        String part = "media/v1/" + camera + "/video/2026/12/29/1800000000000_" +
            other + ".mkv.part";
        if (!OwnedMediaPathPolicy.videoPath(camera, part, true))
            throw new AssertionError("Owned partial path rejected");
        if (!OwnedMediaPathPolicy.videoPath(camera, part.substring(0, part.length() - 5), false))
            throw new AssertionError("Owned final path rejected");
        if (OwnedMediaPathPolicy.videoPath(other, part, true) ||
            OwnedMediaPathPolicy.videoPath(camera, part + "/../clip", true) ||
            OwnedMediaPathPolicy.videoPath(camera, part.replace("/video/", "/image/"), true) ||
            OwnedMediaPathPolicy.videoPath(camera, part, false))
            throw new AssertionError("Unowned path accepted");
        String image = "media/v1/" + camera + "/image/2026/12/31/1800000000000_" +
            other + ".jpg.part";
        if (!OwnedMediaPathPolicy.imagePath(camera, image, true) ||
            !OwnedMediaPathPolicy.imagePath(camera,
                image.substring(0, image.length() - 5), false))
            throw new AssertionError("Owned image path rejected");
        if (OwnedMediaPathPolicy.imagePath(other, image, true) ||
            OwnedMediaPathPolicy.imagePath(camera, image, false) ||
            OwnedMediaPathPolicy.imagePath(camera, image + "/../x", true) ||
            OwnedMediaPathPolicy.imagePath(camera,
                image.replace("/image/", "/video/"), true))
            throw new AssertionError("Unowned image path accepted");
    }
}
