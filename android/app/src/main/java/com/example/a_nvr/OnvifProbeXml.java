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

    public static String deviceXAddr(byte[] bytes, String expectedHost) {
        try {
            Document document = parse(bytes);
            if (document == null || expectedHost == null) return null;
            NodeList matches = document.getElementsByTagNameNS(
                "http://schemas.xmlsoap.org/ws/2005/04/discovery", "ProbeMatch");
            if (matches.getLength() != 1) return null;
            NodeList addresses = ((Element) matches.item(0)).getElementsByTagNameNS(
                "http://schemas.xmlsoap.org/ws/2005/04/discovery", "XAddrs");
            if (addresses.getLength() != 1) return null;
            String[] values = addresses.item(0).getTextContent().trim().split("\\s+");
            for (String value : values) {
                URI uri = URI.create(value);
                if ("http".equalsIgnoreCase(uri.getScheme()) &&
                    expectedHost.equals(uri.getHost()) && uri.getRawUserInfo() == null &&
                    uri.getRawQuery() == null && uri.getRawFragment() == null &&
                    uri.getPort() <= 65535 && uri.getPort() != 0 &&
                    uri.getRawPath() != null && uri.getRawPath().startsWith("/")) {
                    return uri.toASCIIString();
                }
            }
        } catch (Exception ignored) { }
        return null;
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
}
