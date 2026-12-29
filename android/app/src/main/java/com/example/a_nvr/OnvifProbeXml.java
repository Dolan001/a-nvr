package com.example.a_nvr;

import java.io.ByteArrayInputStream;
import java.net.URI;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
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
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(new DefaultHandler() {
            @Override public void fatalError(SAXParseException error) throws SAXParseException {
                throw error;
            }
        });
        return builder.parse(new ByteArrayInputStream(bytes));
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
