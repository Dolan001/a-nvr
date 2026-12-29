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
        equal("EVENT_SERVICE_NOT_LISTED", OnvifProbeXml.classifyServices(xml(prefix + suffix)));
        equal("INVALID_RESPONSE", OnvifProbeXml.classifyServices(xml(
            "<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]>" + prefix + event + suffix)));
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
