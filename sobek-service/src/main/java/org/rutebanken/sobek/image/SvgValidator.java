package org.rutebanken.sobek.image;

import jakarta.validation.ValidationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Validates that a string is a safe, self-contained SVG document: no DTD/entities, scripts,
 * event handlers or references to external resources.
 */
@Component
public class SvgValidator {

    public static final int MAX_SVG_BYTES = 102400;

    private static final String SVG_NAMESPACE = "http://www.w3.org/2000/svg";

    public void validate(String svg) throws ValidationException {
        if (svg == null || svg.isBlank()) {
            throw new ValidationException("SVG content must not be empty");
        }
        if (svg.getBytes(StandardCharsets.UTF_8).length > MAX_SVG_BYTES) {
            throw new ValidationException("SVG content exceeds maximum size of " + MAX_SVG_BYTES + " bytes");
        }

        Document document = parse(svg);
        Element root = document.getDocumentElement();
        if (!"svg".equals(localName(root))
                || (root.getNamespaceURI() != null && !SVG_NAMESPACE.equals(root.getNamespaceURI()))) {
            throw new ValidationException("Root element must be an svg element in the SVG namespace");
        }
        checkElement(root);
    }

    private Document parse(String svg) {
        try {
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
            builder.setErrorHandler(null);
            return builder.parse(new InputSource(new StringReader(svg)));
        } catch (Exception e) {
            throw new ValidationException("SVG content is not valid XML (DOCTYPE and entities are not allowed): " + e.getMessage(), e);
        }
    }

    private void checkElement(Element element) {
        String name = localName(element);
        if ("script".equalsIgnoreCase(name)) {
            throw new ValidationException("SVG must not contain script elements");
        }
        if ("foreignObject".equalsIgnoreCase(name)) {
            throw new ValidationException("SVG must not contain foreignObject elements");
        }
        if ("style".equals(name)) {
            checkCss(element.getTextContent());
        }
        if ("set".equals(name) || "animate".equals(name)) {
            String target = element.getAttribute("attributeName");
            String local = target.substring(target.indexOf(':') + 1).trim();
            if ("href".equalsIgnoreCase(local)) {
                throw new ValidationException("SVG must not animate href attributes");
            }
        }

        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            checkAttribute((Attr) attributes.item(i));
        }

        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element childElement) {
                checkElement(childElement);
            }
        }
    }

    private void checkAttribute(Attr attribute) {
        String name = localName(attribute);
        String value = attribute.getValue();
        if (name.toLowerCase(Locale.ROOT).startsWith("on")) {
            throw new ValidationException("SVG must not contain event handler attribute " + attribute.getName());
        }
        if ("href".equals(name) && !value.trim().startsWith("#")) {
            throw new ValidationException("SVG must only contain internal references (#...) in " + attribute.getName());
        }
        if ("style".equals(name)) {
            checkCss(value);
        }
    }

    private void checkCss(String css) {
        if (css.indexOf('\\') >= 0) {
            throw new ValidationException("SVG styles must not contain CSS escapes");
        }
        String lower = css.toLowerCase(Locale.ROOT);
        for (String forbidden : new String[] {"image-set(", "src(", "expression("}) {
            if (lower.contains(forbidden)) {
                throw new ValidationException("SVG styles must not use " + forbidden + ")");
            }
        }
        if (lower.contains("@import")) {
            throw new ValidationException("SVG styles must not use @import");
        }
        int index = lower.indexOf("url(");
        while (index >= 0) {
            int start = index + 4;
            int end = lower.indexOf(')', start);
            String argument = (end < 0 ? css.substring(start) : css.substring(start, end))
                    .trim().replace("\"", "").replace("'", "").trim();
            if (!argument.startsWith("#")) {
                throw new ValidationException("SVG styles must only use internal url(#...) references");
            }
            index = end < 0 ? -1 : lower.indexOf("url(", end);
        }
    }

    private static String localName(Node node) {
        String name = node.getLocalName();
        return name != null ? name : node.getNodeName();
    }
}
