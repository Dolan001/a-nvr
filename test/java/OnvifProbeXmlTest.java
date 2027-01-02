import com.example.a_nvr.OnvifProbeXml;
import java.nio.charset.StandardCharsets;

public final class OnvifProbeXmlTest {
    private static byte[] xml(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static void equal(String expected, String actual) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) {
        String discovery = "<s:Envelope xmlns:s='http://www.w3.org/2003/05/soap-envelope' " +
            "xmlns:d='http://schemas.xmlsoap.org/ws/2005/04/discovery'><s:Body>" +
            "<d:ProbeMatch><d:XAddrs>http://10.0.0.20:8899/onvif/device_service</d:XAddrs>" +
            "</d:ProbeMatch></s:Body></s:Envelope>";
        equal("http://10.0.0.20:8899/onvif/device_service",
            OnvifProbeXml.deviceXAddr(xml(discovery), "10.0.0.20"));
        if (!OnvifProbeXml.hasProbeMatch(xml(discovery))) throw new AssertionError();
        String discovery2009 = discovery.replace(
            "http://schemas.xmlsoap.org/ws/2005/04/discovery",
            "http://docs.oasis-open.org/ws-dd/ns/discovery/2009/01");
        equal("http://10.0.0.20:8899/onvif/device_service",
            OnvifProbeXml.deviceXAddr(xml(discovery2009), "10.0.0.20"));
        if (!OnvifProbeXml.hasProbeMatch(xml(discovery2009))) throw new AssertionError();
        if (OnvifProbeXml.hasProbeMatch(xml("<bad/>"))) throw new AssertionError();
        equal(null, OnvifProbeXml.deviceXAddr(xml(discovery), "10.0.0.21"));
        equal(null, OnvifProbeXml.deviceXAddr(xml(discovery.replace(
            "10.0.0.20:8899", "public.example:8899")), "10.0.0.20"));
        equal("ONVIF_REPLY_DIFFERENT_HOST", OnvifProbeXml.endpointProblem(xml(
            discovery.replace("10.0.0.20:8899", "public.example:8899")), "10.0.0.20"));
        equal(null, OnvifProbeXml.deviceXAddr(xml(discovery.replace(
            "http://10.0.0.20", "http://user:pass@10.0.0.20")), "10.0.0.20"));
        equal("ONVIF_REPLY_HTTPS_ONLY", OnvifProbeXml.endpointProblem(xml(
            discovery.replace("http://10.0.0.20", "https://10.0.0.20")), "10.0.0.20"));
        String twoMatches = discovery.replace("</d:ProbeMatch>", "</d:ProbeMatch>" +
            "<d:ProbeMatch><d:XAddrs>http://10.0.0.20:8899/another</d:XAddrs></d:ProbeMatch>");
        equal("http://10.0.0.20:8899/onvif/device_service",
            OnvifProbeXml.deviceXAddr(xml(twoMatches), "10.0.0.20"));
        String prefix = "<s:Envelope xmlns:s='http://www.w3.org/2003/05/soap-envelope' " +
            "xmlns:tds='http://www.onvif.org/ver10/device/wsdl'><s:Body><tds:GetServicesResponse>";
        String suffix = "</tds:GetServicesResponse></s:Body></s:Envelope>";
        String event = "<tds:Service><tds:Namespace>http://www.onvif.org/ver10/events/wsdl" +
            "</tds:Namespace></tds:Service>";
        equal("EVENT_SERVICE_ADVERTISED", OnvifProbeXml.classifyServices(xml(prefix + event + suffix)));
        equal("EVENT_SERVICE_ADVERTISED", OnvifProbeXml.classifyServices(xml(
            prefix + event.replace("http://www.onvif.org/ver10/events/wsdl",
                "<![CDATA[http://www.onvif.org/ver10/events/wsdl]]>") + suffix)));
        String eventWithAddress = event.replace("</tds:Service>",
            "<tds:XAddr>http://10.0.0.20/onvif/event_service</tds:XAddr></tds:Service>");
        equal("http://10.0.0.20/onvif/event_service",
            OnvifProbeXml.eventServiceUrl(xml(prefix + eventWithAddress + suffix), "10.0.0.20"));
        equal(null, OnvifProbeXml.eventServiceUrl(
            xml(prefix + eventWithAddress + suffix), "10.0.0.21"));
        String properties = "<e:GetEventPropertiesResponse xmlns:e='http://www.onvif.org/ver10/events/wsdl' " +
            "xmlns:wstop='http://docs.oasis-open.org/wsn/t-1'>" +
            "<wstop:TopicSet><m:RuleEngine xmlns:m='http://www.onvif.org/ver10/topics'/>" +
            "</wstop:TopicSet></e:GetEventPropertiesResponse>";
        equal("EVENT_TOPICS_ADVERTISED", OnvifProbeXml.classifyEventProperties(xml(properties)));
        equal("EVENT_PROPERTIES_INVALID", OnvifProbeXml.classifyEventProperties(xml("<bad/>")));
        String subscription = "<e:CreatePullPointSubscriptionResponse " +
            "xmlns:e='http://www.onvif.org/ver10/events/wsdl' " +
            "xmlns:a='http://www.w3.org/2005/08/addressing'>" +
            "<e:SubscriptionReference><a:Address>" +
            "http://10.0.0.20/onvif/pull?id=fixture</a:Address>" +
            "</e:SubscriptionReference></e:CreatePullPointSubscriptionResponse>";
        equal("http://10.0.0.20/onvif/pull?id=fixture",
            OnvifProbeXml.pullPointUrl(xml(subscription), "10.0.0.20"));
        equal(null, OnvifProbeXml.pullPointUrl(xml(subscription), "10.0.0.21"));
        String pullPrefix = "<e:PullMessagesResponse xmlns:e='http://www.onvif.org/ver10/events/wsdl' " +
            "xmlns:n='http://docs.oasis-open.org/wsn/b-2' " +
            "xmlns:tt='http://www.onvif.org/ver10/schema' " +
            "xmlns:tns1='http://www.onvif.org/ver10/topics'>";
        String pullSuffix = "</e:PullMessagesResponse>";
        String notification = "<n:NotificationMessage><n:Topic>" +
            "tns1:RuleEngine/CellMotionDetector/Motion</n:Topic><n:Message>" +
            "<tt:Message PropertyOperation='Changed'><tt:Data>" +
            "<tt:SimpleItem Name='State' Value='true'/></tt:Data></tt:Message>" +
            "</n:Message></n:NotificationMessage>";
        equal("PULL_IDLE_OK", OnvifProbeXml.classifyPulledEvents(xml(pullPrefix + pullSuffix)));
        equal("MOTION_START", OnvifProbeXml.classifyPulledEvents(
            xml(pullPrefix + notification + pullSuffix)));
        String sourceNotification = notification.replace("<tt:Data>",
            "<tt:Source><tt:SimpleItem Name='VideoSourceConfigurationToken' " +
            "Value='fixture-source'/></tt:Source><tt:Data>");
        String endNotification = sourceNotification.replace("Value='true'", "Value='false'");
        java.util.List<OnvifProbeXml.MotionTransition> transitions =
            OnvifProbeXml.motionTransitions(xml(pullPrefix + sourceNotification +
                endNotification + pullSuffix));
        if (transitions == null || transitions.size() != 2 ||
            !"START".equals(transitions.get(0).edge) ||
            !"END".equals(transitions.get(1).edge) ||
            !transitions.get(0).source.equals(transitions.get(1).source) ||
            !transitions.get(0).source.contains("fixture-source"))
            throw new AssertionError("Ordered transitions or source identity lost");
        if (!OnvifProbeXml.motionTransitions(xml(pullPrefix +
                notification.replace("PropertyOperation='Changed'",
                    "PropertyOperation='Initialized'") + pullSuffix)).isEmpty())
            throw new AssertionError("Initialization is not a new trigger");
        if (!OnvifProbeXml.motionTransitions(xml(pullPrefix +
                notification.replace("CellMotionDetector/Motion", "Other/Status") +
                pullSuffix)).isEmpty())
            throw new AssertionError("Unrelated topic accepted as motion");
        if (OnvifProbeXml.motionTransitions(xml("<bad/>")) != null)
            throw new AssertionError("Unrelated XML accepted as a pull response");
        equal("OTHER_NOTIFICATIONS", OnvifProbeXml.classifyPulledEvents(
            xml(pullPrefix + notification.replace("CellMotionDetector/Motion", "Other/Status") +
                pullSuffix)));
        equal("MOTION_INITIALIZED_ONLY", OnvifProbeXml.classifyPulledEvents(
            xml(pullPrefix + notification.replace("PropertyOperation='Changed'",
                "PropertyOperation='Initialized'") + pullSuffix)));
        equal("EVENT_SERVICE_NOT_LISTED", OnvifProbeXml.classifyServices(xml(prefix + suffix)));
        String capabilities = "<s:Envelope xmlns:s='http://www.w3.org/2003/05/soap-envelope' " +
            "xmlns:tds='http://www.onvif.org/ver10/device/wsdl' " +
            "xmlns:tt='http://www.onvif.org/ver10/schema'><s:Body>" +
            "<tds:GetCapabilitiesResponse><tds:Capabilities><tt:Events><tt:XAddr>" +
            "http://10.0.0.20:80/onvif/events</tt:XAddr></tt:Events></tds:Capabilities>" +
            "</tds:GetCapabilitiesResponse></s:Body></s:Envelope>";
        equal("EVENT_SERVICE_ADVERTISED", OnvifProbeXml.classifyEventCapabilities(
            xml(capabilities), "10.0.0.20"));
        equal("EVENT_ENDPOINT_UNVERIFIED", OnvifProbeXml.classifyEventCapabilities(
            xml(capabilities), "10.0.0.21"));
        equal("NOT_ONVIF_REPLY", OnvifProbeXml.classifyEventCapabilities(
            xml("<html/>"), "10.0.0.20"));
        equal("HTML_REPLY", OnvifProbeXml.classifyUnexpectedReply(xml("<html/>")));
        equal("HTML_REPLY", OnvifProbeXml.classifyUnexpectedReply(xml("<!DOCTYPE html><html>")));
        equal("SOAP_AUTH_FAULT", OnvifProbeXml.classifyUnexpectedReply(xml(
            "<s:Envelope xmlns:s='http://www.w3.org/2003/05/soap-envelope'>" +
            "<s:Body><s:Fault><s:Reason>NotAuthorized</s:Reason></s:Fault>" +
            "</s:Body></s:Envelope>")));
        equal("XML_BAD_PROLOG", OnvifProbeXml.classifyUnexpectedReply(xml("not xml")));
        equal("INVALID_RESPONSE", OnvifProbeXml.classifyServices(xml(
            "<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]>" + prefix + event + suffix)));
        equal("INVALID_RESPONSE", OnvifProbeXml.classifyServices(new byte[] {
            (byte) 0xff, (byte) 0xfe, '<', 0
        }));
        equal("INVALID_RESPONSE", OnvifProbeXml.classifyServices(xml("<bad/>")));
        equal("STANDARD_AUTH_REQUIRED", OnvifProbeXml.classifyStandardDeviceReply(401, null));
        equal("STANDARD_AUTH_REQUIRED", OnvifProbeXml.classifyStandardDeviceReply(403, null));
        equal("STANDARD_PATH_NOT_FOUND", OnvifProbeXml.classifyStandardDeviceReply(404, null));
        equal("STANDARD_REDIRECT_BLOCKED", OnvifProbeXml.classifyStandardDeviceReply(302, null));
        equal("STANDARD_REQUEST_REJECTED", OnvifProbeXml.classifyStandardDeviceReply(400, null));
        equal("STANDARD_REQUEST_REJECTED", OnvifProbeXml.classifyStandardDeviceReply(405, null));
        equal("STANDARD_SERVER_ERROR", OnvifProbeXml.classifyStandardDeviceReply(500, null));
        equal("STANDARD_TIMEOUT", OnvifProbeXml.classifyStandardDeviceReply(-2, null));
        equal("STANDARD_TRANSPORT_FAILED", OnvifProbeXml.classifyStandardDeviceReply(-1, null));
        equal("STANDARD_HTTP_DISABLED", OnvifProbeXml.classifyStandardDeviceReply(-4, null));
        equal("PERMISSION_DENIED", OnvifProbeXml.classifyStandardDeviceReply(-3, null));
        equal("EVENT_SERVICE_ADVERTISED", OnvifProbeXml.classifyStandardDeviceReply(
            200, xml(prefix + event + suffix)));
        equal("STANDARD_NOT_ONVIF", OnvifProbeXml.classifyStandardDeviceReply(
            200, xml("<html/>")));
    }
}
