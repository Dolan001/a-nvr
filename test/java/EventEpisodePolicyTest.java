import com.example.a_nvr.EventEpisodePolicy;
import com.example.a_nvr.OnvifProbeXml;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class EventEpisodePolicyTest {
    private static OnvifProbeXml.MotionTransition transition(
        String source, boolean start) {
        String xml = "<e:PullMessagesResponse " +
            "xmlns:e='http://www.onvif.org/ver10/events/wsdl' " +
            "xmlns:n='http://docs.oasis-open.org/wsn/b-2' " +
            "xmlns:t='http://www.onvif.org/ver10/topics' " +
            "xmlns:s='http://www.onvif.org/ver10/schema'>" +
            "<n:NotificationMessage><n:Topic>t:VideoSource/MotionAlarm</n:Topic>" +
            "<s:Message PropertyOperation='Changed'><s:Source>" +
            "<s:SimpleItem Name='VideoSourceToken' Value='" + source + "'/>" +
            "</s:Source><s:Data><s:SimpleItem Name='State' Value='" +
            start + "'/></s:Data></s:Message></n:NotificationMessage>" +
            "</e:PullMessagesResponse>";
        List<OnvifProbeXml.MotionTransition> transitions = OnvifProbeXml.motionTransitions(
            xml.getBytes(StandardCharsets.UTF_8));
        if (transitions == null || transitions.size() != 1) throw new AssertionError();
        return transitions.get(0);
    }

    private static void equal(EventEpisodePolicy.Action expected,
        EventEpisodePolicy.Action actual) {
        if (expected != actual) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        EventEpisodePolicy reducer = new EventEpisodePolicy();
        equal(EventEpisodePolicy.Action.OPEN, reducer.accept(transition("one", true), 1000));
        equal(EventEpisodePolicy.Action.NONE, reducer.accept(transition("one", true), 1100));
        equal(EventEpisodePolicy.Action.NONE, reducer.accept(transition("two", true), 1200));
        equal(EventEpisodePolicy.Action.NONE, reducer.accept(transition("one", false), 1300));
        equal(EventEpisodePolicy.Action.CLOSE, reducer.accept(transition("two", false), 1400));
        equal(EventEpisodePolicy.Action.NONE, reducer.accept(transition("two", false), 1500));
        equal(EventEpisodePolicy.Action.OPEN, reducer.accept(transition("one", true), 2000));
        equal(EventEpisodePolicy.Action.NONE, reducer.watchdog(301999));
        equal(EventEpisodePolicy.Action.CLOSE_UNCERTAIN, reducer.watchdog(302000));
        equal(EventEpisodePolicy.Action.NONE, reducer.accept(transition("one", false), 302001));
        equal(EventEpisodePolicy.Action.OPEN, reducer.accept(transition("one", true), 303000));
        equal(EventEpisodePolicy.Action.CLOSE_UNCERTAIN, reducer.lost());
        if (reducer.isActive()) throw new AssertionError("Feed loss retained active episode");
    }
}
