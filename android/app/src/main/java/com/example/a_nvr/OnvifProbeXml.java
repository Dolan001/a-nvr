package com.example.a_nvr;

import java.net.URI;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

/** Strict, bounded Phase 0 ONVIF response classifier. Never returns response XML to Flutter. */
public final class OnvifProbeXml {
    private OnvifProbeXml() {}

    private static Document parse(byte[] bytes) throws Exception {
        if (bytes == null || bytes.length == 0 || bytes.length > 65536) return null;
        // Android's bundled DOM factory rejects Xerces security feature names. Enforce
        // UTF-8 and reject DTD/entity declarations before invoking that parser.
        String xml = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString();
        if (xml.indexOf('\0') >= 0 || forbiddenMarkup(xml)) return null;
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((publicId, systemId) -> {
            throw new org.xml.sax.SAXException("External XML entity blocked");
        });
        builder.setErrorHandler(new DefaultHandler() {
            @Override public void fatalError(SAXParseException error) throws SAXParseException {
                throw error;
            }
        });
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private static boolean forbiddenMarkup(String xml) {
        int cursor = 0;
        while (true) {
            int at = xml.indexOf("<!", cursor);
            if (at < 0) return false;
            String close;
            int start;
            if (xml.startsWith("<![CDATA[", at)) {
                close = "]]>";
                start = at + 9;
            } else if (xml.startsWith("<!--", at)) {
                close = "-->";
                start = at + 4;
            } else return true;
            int end = xml.indexOf(close, start);
            if (end < 0) return true;
            cursor = end + close.length();
        }
    }

    public static boolean hasProbeMatch(byte[] bytes) {
        try {
            Document document = parse(bytes);
            return document != null && (document.getElementsByTagNameNS(
                "http://schemas.xmlsoap.org/ws/2005/04/discovery", "ProbeMatch").getLength() > 0 ||
                document.getElementsByTagNameNS(
                    "http://docs.oasis-open.org/ws-dd/ns/discovery/2009/01", "ProbeMatch")
                    .getLength() > 0);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static String deviceXAddr(byte[] bytes, String expectedHost) {
        try {
            Document document = parse(bytes);
            if (document == null || expectedHost == null) return null;
            String[] discoveryNamespaces = {
                "http://schemas.xmlsoap.org/ws/2005/04/discovery",
                "http://docs.oasis-open.org/ws-dd/ns/discovery/2009/01"
            };
            for (String namespace : discoveryNamespaces) {
                NodeList matches = document.getElementsByTagNameNS(namespace, "ProbeMatch");
                for (int i = 0; i < matches.getLength(); i++) {
                    NodeList addresses = ((Element) matches.item(i))
                        .getElementsByTagNameNS(namespace, "XAddrs");
                    for (int j = 0; j < addresses.getLength(); j++) {
                        String[] values = addresses.item(j).getTextContent().trim().split("\\s+");
                        for (String value : values) {
                            try {
                                URI uri = URI.create(value);
                                if ("http".equalsIgnoreCase(uri.getScheme()) &&
                                    expectedHost.equals(uri.getHost()) && uri.getRawUserInfo() == null &&
                                    uri.getRawQuery() == null && uri.getRawFragment() == null &&
                                    uri.getPort() <= 65535 && uri.getPort() != 0 &&
                                    uri.getRawPath() != null && uri.getRawPath().startsWith("/")) {
                                    return uri.toASCIIString();
                                }
                            } catch (IllegalArgumentException ignored) { }
                        }
                    }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    public static String endpointProblem(byte[] bytes, String expectedHost) {
        try {
            Document document = parse(bytes);
            if (document == null) return "ONVIF_REPLY_INVALID_XML";
            boolean sawMatch = false;
            boolean sawAddress = false;
            boolean differentHost = false;
            boolean httpsOnly = false;
            String[] discoveryNamespaces = {
                "http://schemas.xmlsoap.org/ws/2005/04/discovery",
                "http://docs.oasis-open.org/ws-dd/ns/discovery/2009/01"
            };
            for (String namespace : discoveryNamespaces) {
                NodeList matches = document.getElementsByTagNameNS(namespace, "ProbeMatch");
                sawMatch |= matches.getLength() > 0;
                for (int i = 0; i < matches.getLength(); i++) {
                    NodeList addresses = ((Element) matches.item(i))
                        .getElementsByTagNameNS(namespace, "XAddrs");
                    sawAddress |= addresses.getLength() > 0;
                    for (int j = 0; j < addresses.getLength(); j++) {
                        for (String value : addresses.item(j).getTextContent().trim().split("\\s+")) {
                            try {
                                URI uri = URI.create(value);
                                if (uri.getHost() != null && !expectedHost.equals(uri.getHost()))
                                    differentHost = true;
                                if (expectedHost.equals(uri.getHost()) &&
                                    "https".equalsIgnoreCase(uri.getScheme())) httpsOnly = true;
                            } catch (IllegalArgumentException ignored) { }
                        }
                    }
                }
            }
            if (!sawMatch) return "ONVIF_REPLY_INVALID_XML";
            if (!sawAddress) return "ONVIF_REPLY_NO_XADDR";
            if (differentHost) return "ONVIF_REPLY_DIFFERENT_HOST";
            if (httpsOnly) return "ONVIF_REPLY_HTTPS_ONLY";
            return "ONVIF_REPLY_NO_SAFE_ENDPOINT";
        } catch (Exception ignored) {
            return "ONVIF_REPLY_INVALID_XML";
        }
    }

    public static String classifyServices(byte[] bytes) {
        try {
            Document document = parse(bytes);
            if (document == null) return "INVALID_RESPONSE";
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/device/wsdl", "GetServicesResponse");
            if (responses.getLength() != 1) return "INVALID_RESPONSE";
            NodeList services = ((Element) responses.item(0)).getElementsByTagNameNS(
                "http://www.onvif.org/ver10/device/wsdl", "Service");
            for (int i = 0; i < services.getLength(); i++) {
                NodeList namespaces = ((Element) services.item(i)).getElementsByTagNameNS(
                    "http://www.onvif.org/ver10/device/wsdl", "Namespace");
                if (namespaces.getLength() == 1 &&
                    "http://www.onvif.org/ver10/events/wsdl".equals(
                        namespaces.item(0).getTextContent().trim())) {
                    return "EVENT_SERVICE_ADVERTISED";
                }
            }
            return "EVENT_SERVICE_NOT_LISTED";
        } catch (Exception ignored) {
            return "INVALID_RESPONSE";
        }
    }

    /** Internal same-host Events endpoint; never send this URL over the platform channel. */
    public static String eventServiceUrl(byte[] bytes, String expectedHost) {
        try {
            Document document = parse(bytes);
            if (document == null || expectedHost == null) return null;
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/device/wsdl", "GetServicesResponse");
            if (responses.getLength() != 1) return null;
            NodeList services = ((Element) responses.item(0)).getElementsByTagNameNS(
                "http://www.onvif.org/ver10/device/wsdl", "Service");
            for (int i = 0; i < services.getLength(); i++) {
                Element service = (Element) services.item(i);
                NodeList namespaces = service.getElementsByTagNameNS(
                    "http://www.onvif.org/ver10/device/wsdl", "Namespace");
                if (namespaces.getLength() != 1 ||
                    !"http://www.onvif.org/ver10/events/wsdl".equals(
                        namespaces.item(0).getTextContent().trim())) continue;
                NodeList addresses = service.getElementsByTagNameNS(
                    "http://www.onvif.org/ver10/device/wsdl", "XAddr");
                if (addresses.getLength() != 1) return null;
                return safeEndpoint(addresses.item(0).getTextContent(), expectedHost, false);
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static String safeEndpoint(String value, String expectedHost,
        boolean allowQuery) {
        try {
            if (value == null || value.length() > 1024) return null;
            URI uri = URI.create(value.trim());
            if (!"http".equalsIgnoreCase(uri.getScheme()) ||
                !expectedHost.equals(uri.getHost()) || uri.getRawUserInfo() != null ||
                (!allowQuery && uri.getRawQuery() != null) ||
                uri.getRawFragment() != null || uri.getPort() == 0 ||
                uri.getPort() > 65535 || uri.getRawPath() == null ||
                !uri.getRawPath().startsWith("/")) return null;
            return uri.toASCIIString();
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static String classifyEventProperties(byte[] bytes) {
        try {
            Document document = parse(bytes);
            if (document == null) return "EVENT_PROPERTIES_INVALID";
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/events/wsdl", "GetEventPropertiesResponse");
            if (responses.getLength() != 1) return "EVENT_PROPERTIES_INVALID";
            NodeList topics = ((Element) responses.item(0)).getElementsByTagNameNS(
                "http://docs.oasis-open.org/wsn/t-1", "TopicSet");
            if (topics.getLength() == 0) topics = ((Element) responses.item(0))
                .getElementsByTagNameNS("http://www.onvif.org/ver10/events/wsdl", "TopicSet");
            if (topics.getLength() != 1) return "EVENT_TOPICS_NOT_LISTED";
            NodeList children = topics.item(0).getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i) instanceof Element) return "EVENT_TOPICS_ADVERTISED";
            }
            return "EVENT_TOPICS_NOT_LISTED";
        } catch (Exception ignored) {
            return "EVENT_PROPERTIES_INVALID";
        }
    }

    /** Same-host subscription endpoint may carry a bounded camera session query. */
    public static String pullPointUrl(byte[] bytes, String expectedHost) {
        try {
            Document document = parse(bytes);
            if (document == null || expectedHost == null) return null;
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/events/wsdl", "CreatePullPointSubscriptionResponse");
            if (responses.getLength() != 1) return null;
            Element response = (Element) responses.item(0);
            NodeList references = response.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/events/wsdl", "SubscriptionReference");
            if (references.getLength() != 1) return null;
            Element reference = (Element) references.item(0);
            NodeList addresses = reference.getElementsByTagNameNS(
                "http://www.w3.org/2005/08/addressing", "Address");
            if (addresses.getLength() == 0) addresses = reference.getElementsByTagNameNS(
                "http://schemas.xmlsoap.org/ws/2004/08/addressing", "Address");
            if (addresses.getLength() != 1) return null;
            return safeEndpoint(addresses.item(0).getTextContent(), expectedHost, true);
        } catch (Exception ignored) { return null; }
    }

    /** Internal ordered camera-origin transitions from one bounded PullMessages response. */
    public static List<MotionTransition> motionTransitions(byte[] bytes) {
        try {
            Document document = parse(bytes);
            if (document == null) return null;
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/events/wsdl", "PullMessagesResponse");
            if (responses.getLength() != 1) return null;
            NodeList notifications = ((Element) responses.item(0)).getElementsByTagNameNS(
                "http://docs.oasis-open.org/wsn/b-2", "NotificationMessage");
            if (notifications.getLength() > 32) return null;
            List<MotionTransition> found = new ArrayList<>();
            for (int i = 0; i < notifications.getLength(); i++) {
                Element notification = (Element) notifications.item(i);
                NodeList topics = notification.getElementsByTagNameNS(
                    "http://docs.oasis-open.org/wsn/b-2", "Topic");
                if (topics.getLength() != 1) continue;
                Element topic = (Element) topics.item(0);
                String expression = topic.getTextContent().trim();
                int colon = expression.indexOf(':');
                if (colon < 1) continue;
                String namespace = topic.lookupNamespaceURI(expression.substring(0, colon));
                String path = expression.substring(colon + 1);
                if (!"http://www.onvif.org/ver10/topics".equals(namespace) ||
                    !("RuleEngine/CellMotionDetector/Motion".equals(path) ||
                        "VideoSource/MotionAlarm".equals(path))) continue;
                NodeList messages = notification.getElementsByTagNameNS(
                    "http://www.onvif.org/ver10/schema", "Message");
                if (messages.getLength() > 4) return null;
                for (int j = 0; j < messages.getLength(); j++) {
                    Element message = (Element) messages.item(j);
                    if (!"Changed".equals(message.getAttribute("PropertyOperation"))) continue;
                    String source = sourceKey(message);
                    NodeList data = message.getElementsByTagNameNS(
                        "http://www.onvif.org/ver10/schema", "Data");
                    if (data.getLength() != 1) continue;
                    NodeList items = ((Element) data.item(0)).getElementsByTagNameNS(
                        "http://www.onvif.org/ver10/schema", "SimpleItem");
                    if (items.getLength() > 16) return null;
                    for (int k = 0; k < items.getLength(); k++) {
                        Element item = (Element) items.item(k);
                        if (!("State".equals(item.getAttribute("Name")) ||
                            "IsMotion".equals(item.getAttribute("Name")))) continue;
                        String value = item.getAttribute("Value");
                        String edge = "true".equalsIgnoreCase(value) || "1".equals(value)
                            ? "START" : "false".equalsIgnoreCase(value) || "0".equals(value)
                            ? "END" : null;
                        if (edge != null) found.add(new MotionTransition(path, source, edge));
                        break;
                    }
                }
            }
            return Collections.unmodifiableList(found);
        } catch (Exception ignored) { return null; }
    }

    private static String sourceKey(Element message) {
        NodeList sources = message.getElementsByTagNameNS(
            "http://www.onvif.org/ver10/schema", "Source");
        if (sources.getLength() != 1) return "";
        NodeList items = ((Element) sources.item(0)).getElementsByTagNameNS(
            "http://www.onvif.org/ver10/schema", "SimpleItem");
        if (items.getLength() > 8) return "";
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String name = item.getAttribute("Name");
            String value = item.getAttribute("Value");
            if (name.length() > 64 || value.length() > 128) return "";
            key.append(name).append('=').append(value).append(';');
        }
        return key.toString();
    }

    public static final class MotionTransition {
        public final String topic;
        public final String source;
        public final String edge;

        private MotionTransition(String topic, String source, String edge) {
            this.topic = topic;
            this.source = source;
            this.edge = edge;
        }
    }

    /** Fixed result only. A notification is not automatically a motion event. */
    public static String classifyPulledEvents(byte[] bytes) {
        try {
            Document document = parse(bytes);
            if (document == null) return "PULL_INVALID";
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/events/wsdl", "PullMessagesResponse");
            if (responses.getLength() != 1) return "PULL_INVALID";
            NodeList notifications = ((Element) responses.item(0)).getElementsByTagNameNS(
                "http://docs.oasis-open.org/wsn/b-2", "NotificationMessage");
            if (notifications.getLength() == 0) return "PULL_IDLE_OK";
            boolean motionTopic = false;
            boolean initialized = false;
            boolean messageSeen = false;
            for (int i = 0; i < notifications.getLength(); i++) {
                Element notification = (Element) notifications.item(i);
                NodeList topics = notification.getElementsByTagNameNS(
                    "http://docs.oasis-open.org/wsn/b-2", "Topic");
                if (topics.getLength() != 1) continue;
                Element topic = (Element) topics.item(0);
                String expression = topic.getTextContent().trim();
                int colon = expression.indexOf(':');
                if (colon < 1) continue;
                String namespace = topic.lookupNamespaceURI(expression.substring(0, colon));
                String path = expression.substring(colon + 1);
                if (!"http://www.onvif.org/ver10/topics".equals(namespace) ||
                    !("RuleEngine/CellMotionDetector/Motion".equals(path) ||
                        "VideoSource/MotionAlarm".equals(path))) continue;
                motionTopic = true;
                NodeList messages = notification.getElementsByTagNameNS(
                    "http://www.onvif.org/ver10/schema", "Message");
                for (int j = 0; j < messages.getLength(); j++) {
                    Element message = (Element) messages.item(j);
                    messageSeen = true;
                    if ("Initialized".equals(message.getAttribute("PropertyOperation"))) {
                        initialized = true;
                        continue;
                    }
                    NodeList data = message.getElementsByTagNameNS(
                        "http://www.onvif.org/ver10/schema", "Data");
                    for (int k = 0; k < data.getLength(); k++) {
                        NodeList items = ((Element) data.item(k)).getElementsByTagNameNS(
                            "http://www.onvif.org/ver10/schema", "SimpleItem");
                        for (int m = 0; m < items.getLength(); m++) {
                            Element item = (Element) items.item(m);
                            if (!("State".equals(item.getAttribute("Name")) ||
                                "IsMotion".equals(item.getAttribute("Name")))) continue;
                            if ("true".equalsIgnoreCase(item.getAttribute("Value")) ||
                                "1".equals(item.getAttribute("Value"))) return "MOTION_START";
                            if ("false".equalsIgnoreCase(item.getAttribute("Value")) ||
                                "0".equals(item.getAttribute("Value"))) return "MOTION_END";
                        }
                    }
                }
            }
            if (initialized) return "MOTION_INITIALIZED_ONLY";
            if (messageSeen) return "MOTION_DATA_UNMAPPED";
            return motionTopic ? "MOTION_TOPIC_UNMAPPED" : "OTHER_NOTIFICATIONS";
        } catch (Exception ignored) { return "PULL_INVALID"; }
    }

    /** Only a same-camera HTTP Events address is a usable lead, never event proof. */
    public static String classifyEventCapabilities(byte[] bytes, String expectedHost) {
        try {
            Document document = parse(bytes);
            if (document == null || expectedHost == null) return "NOT_ONVIF_REPLY";
            NodeList responses = document.getElementsByTagNameNS(
                "http://www.onvif.org/ver10/device/wsdl", "GetCapabilitiesResponse");
            if (responses.getLength() != 1) return "NOT_ONVIF_REPLY";
            NodeList events = ((Element) responses.item(0)).getElementsByTagNameNS(
                "http://www.onvif.org/ver10/schema", "Events");
            if (events.getLength() == 0) return "EVENT_SERVICE_NOT_LISTED";
            for (int i = 0; i < events.getLength(); i++) {
                NodeList addresses = ((Element) events.item(i)).getElementsByTagNameNS(
                    "http://www.onvif.org/ver10/schema", "XAddr");
                for (int j = 0; j < addresses.getLength(); j++) {
                    try {
                        URI uri = URI.create(addresses.item(j).getTextContent().trim());
                        if ("http".equalsIgnoreCase(uri.getScheme()) &&
                            expectedHost.equals(uri.getHost()) && uri.getRawUserInfo() == null &&
                            uri.getRawQuery() == null && uri.getRawFragment() == null &&
                            uri.getPort() <= 65535 && uri.getPort() != 0 &&
                            uri.getRawPath() != null && uri.getRawPath().startsWith("/")) {
                            return "EVENT_SERVICE_ADVERTISED";
                        }
                    } catch (IllegalArgumentException ignored) { }
                }
            }
            return "EVENT_ENDPOINT_UNVERIFIED";
        } catch (Exception ignored) {
            return "NOT_ONVIF_REPLY";
        }
    }

    /** Fixed diagnostic categories only; never return the camera's XML or fault text. */
    public static String classifyUnexpectedReply(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "EMPTY_REPLY";
        if (bytes.length >= 2 && (bytes[0] & 0xff) == 0x1f &&
            (bytes[1] & 0xff) == 0x8b) return "GZIP_REPLY";
        if (bytes.length >= 2 && ((bytes[0] & 0xff) == 0xff &&
            (bytes[1] & 0xff) == 0xfe || (bytes[0] & 0xff) == 0xfe &&
            (bytes[1] & 0xff) == 0xff)) return "UTF16_REPLY";
        String prefix = new String(bytes, 0, Math.min(bytes.length, 96),
            java.nio.charset.StandardCharsets.US_ASCII).trim().toLowerCase(java.util.Locale.ROOT);
        if (prefix.startsWith("<!doctype html") || prefix.startsWith("<html"))
            return "HTML_REPLY";
        if (prefix.startsWith("{")) return "JSON_REPLY";
        try {
            Document document = parse(bytes);
            if (document == null) return "EMPTY_OR_OVERSIZED_REPLY";
            Element root = document.getDocumentElement();
            if ("html".equalsIgnoreCase(root.getLocalName()) ||
                "html".equalsIgnoreCase(root.getNodeName())) return "HTML_REPLY";
            NodeList faults = document.getElementsByTagNameNS(
                "http://www.w3.org/2003/05/soap-envelope", "Fault");
            if (faults.getLength() == 0) faults = document.getElementsByTagNameNS(
                "http://schemas.xmlsoap.org/soap/envelope/", "Fault");
            if (faults.getLength() > 0) {
                String text = faults.item(0).getTextContent();
                if (text != null && text.length() <= 4096) {
                    if (text.contains("NotAuthorized") || text.contains("Unauthorized"))
                        return "SOAP_AUTH_FAULT";
                    if (text.contains("ActionNotSupported") || text.contains("NoSuchService"))
                        return "SOAP_ACTION_FAULT";
                }
                return "SOAP_OTHER_FAULT";
            }
            if ("Envelope".equals(root.getLocalName())) return "SOAP_UNEXPECTED_REPLY";
            return "OTHER_XML_REPLY";
        } catch (SAXParseException error) {
            String reason = error.getMessage();
            if (reason != null) {
                if (reason.contains("DOCTYPE is disallowed")) return "XML_DTD_REJECTED";
                if (reason.contains("Content is not allowed in prolog"))
                    return "XML_BAD_PROLOG";
                if (reason.contains("must start and end within the same entity") ||
                    reason.contains("Premature end of file")) return "XML_TRUNCATED";
                if (reason.contains("prefix") && reason.contains("not bound"))
                    return "XML_NAMESPACE_ERROR";
            }
            return prefix.startsWith("<") ? "MALFORMED_XML_REPLY" : "NON_XML_REPLY";
        } catch (javax.xml.parsers.ParserConfigurationException ignored) {
            return "XML_PARSER_CONFIGURATION";
        } catch (UnsupportedOperationException ignored) {
            return "XML_PARSER_UNSUPPORTED";
        } catch (Exception ignored) {
            return prefix.startsWith("<") ? "XML_PARSER_ERROR" : "NON_XML_REPLY";
        }
    }

    /** A standard-path HTTP reply is only a lead; it never proves live events. */
    public static String classifyStandardDeviceReply(int status, byte[] bytes) {
        if (status == -4) return "STANDARD_HTTP_DISABLED";
        if (status == -3) return "PERMISSION_DENIED";
        if (status == -2) return "STANDARD_TIMEOUT";
        if (status == -1) return "STANDARD_TRANSPORT_FAILED";
        if (status == 401 || status == 403) return "STANDARD_AUTH_REQUIRED";
        if (status == 404) return "STANDARD_PATH_NOT_FOUND";
        if (status >= 300 && status < 400) return "STANDARD_REDIRECT_BLOCKED";
        if (status == 400 || status == 405) return "STANDARD_REQUEST_REJECTED";
        if (status >= 500) return "STANDARD_SERVER_ERROR";
        if (status != 200) return "STANDARD_PATH_UNAVAILABLE";
        String services = classifyServices(bytes);
        return "INVALID_RESPONSE".equals(services) ? "STANDARD_NOT_ONVIF" : services;
    }
}
