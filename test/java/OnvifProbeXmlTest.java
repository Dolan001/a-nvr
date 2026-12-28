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
        equal(null, OnvifProbeXml.deviceXAddr(xml(discovery), "10.0.0.21"));
        equal(null, OnvifProbeXml.deviceXAddr(xml(discovery.replace(
            "10.0.0.20:8899", "public.example:8899")), "10.0.0.20"));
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
    }
}
