package org.rutebanken.sobek.image;

import jakarta.validation.ValidationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Attr;
import org.w3c.dom.Comment;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Validates that a string is a safe, self-contained, static SVG document. Only the elements and attributes listed here are
 * allowed, spelled exactly as in the SVG specification. Everything else is rejected, never removed.
 * <p>
 * An allowlist is used because the string may end up in an HTML page, whose parser builds another tree from it than the
 * XML parser does here. The rules that keep the two in step:
 * <ul>
 *   <li>No CDATA sections, processing instructions or comments that an HTML parser ends earlier than an XML parser.</li>
 *   <li>No element name prefixes, and XML 1.0 only (XML 1.1 has line breaks that are not white space in HTML).</li>
 *   <li>title, desc, metadata and style have text only: elements in title and desc are HTML elements in an HTML page.</li>
 * </ul>
 * Links (a) and animation (set, animate, animateTransform, animateMotion, animateColor, discard) are not allowed at all: an
 * icon does not need them, and both can be used to run scripts. Neither is image, which an HTML parser can read as img.
 */
@Component
public class SvgValidator {

    public static final int MAX_SVG_BYTES = 102400;
    /** The deepest nesting of elements, the root included. */
    public static final int MAX_DEPTH = 100;

    private static final String SVG_NAMESPACE = "http://www.w3.org/2000/svg";
    private static final String XLINK_NAMESPACE = "http://www.w3.org/1999/xlink";

    private static final Set<String> TEXT_ONLY_ELEMENTS = Set.of("title", "desc", "metadata", "style");

    private static final Set<String> ALLOWED_ELEMENTS = Set.of(
            "svg", "g", "defs", "symbol", "use", "switch",
            "title", "desc", "metadata", "style",
            "path", "rect", "circle", "ellipse", "line", "polyline", "polygon",
            "text", "tspan", "textPath",
            "linearGradient", "radialGradient", "stop", "clipPath", "mask", "pattern", "marker",
            "filter", "feBlend", "feColorMatrix", "feComponentTransfer", "feComposite", "feConvolveMatrix",
            "feDiffuseLighting", "feDisplacementMap", "feDistantLight", "feDropShadow", "feFlood", "feFuncA", "feFuncB",
            "feFuncG", "feFuncR", "feGaussianBlur", "feImage", "feMerge", "feMergeNode", "feMorphology", "feOffset",
            "fePointLight", "feSpecularLighting", "feSpotLight", "feTile", "feTurbulence");

    /** The allowed attributes without a namespace. */
    private static final Set<String> ALLOWED_ATTRIBUTES = Set.of(
            // General
            "id", "class", "style", "lang", "role", "focusable", "tabindex", "type", "media", "href", "data-name",
            "aria-label", "aria-labelledby", "aria-describedby", "aria-hidden",
            "requiredFeatures", "systemLanguage",
            // Document and geometry
            "version", "baseProfile", "viewBox", "preserveAspectRatio", "width", "height", "x", "y", "x1", "y1", "x2", "y2",
            "cx", "cy", "r", "rx", "ry", "fx", "fy", "fr", "d", "points", "pathLength", "transform",
            // Text
            "dx", "dy", "rotate", "textLength", "lengthAdjust", "startOffset", "method", "spacing", "side",
            // Gradients, patterns, clip paths, masks and markers
            "gradientUnits", "gradientTransform", "spreadMethod", "offset", "patternUnits", "patternContentUnits",
            "patternTransform", "clipPathUnits", "maskUnits", "maskContentUnits", "markerUnits", "markerWidth", "markerHeight",
            "refX", "refY", "orient",
            // Filters
            "filterUnits", "primitiveUnits", "filterRes", "in", "in2", "result", "mode", "values", "operator", "k1", "k2", "k3",
            "k4", "order", "kernelMatrix", "divisor", "bias", "targetX", "targetY", "edgeMode", "kernelUnitLength",
            "preserveAlpha", "surfaceScale", "diffuseConstant", "specularConstant", "specularExponent", "limitingConeAngle",
            "pointsAtX", "pointsAtY", "pointsAtZ", "z", "azimuth", "elevation", "scale", "xChannelSelector",
            "yChannelSelector", "tableValues", "slope", "intercept", "amplitude", "exponent", "stdDeviation", "radius",
            "baseFrequency", "numOctaves", "seed", "stitchTiles",
            // Presentation
            "alignment-baseline", "baseline-shift", "clip", "clip-path", "clip-rule", "color", "color-interpolation",
            "color-interpolation-filters", "color-rendering", "cursor", "direction", "display", "dominant-baseline",
            "enable-background", "fill", "fill-opacity", "fill-rule", "filter", "flood-color", "flood-opacity", "font",
            "font-family", "font-size", "font-size-adjust", "font-stretch", "font-style", "font-variant", "font-weight",
            "glyph-orientation-horizontal", "glyph-orientation-vertical", "image-rendering", "isolation", "kerning",
            "letter-spacing", "lighting-color", "marker-end", "marker-mid", "marker-start", "mask", "mask-type",
            "mix-blend-mode", "opacity", "overflow", "paint-order", "pointer-events", "shape-rendering", "stop-color",
            "stop-opacity", "stroke", "stroke-dasharray", "stroke-dashoffset", "stroke-linecap", "stroke-linejoin",
            "stroke-miterlimit", "stroke-opacity", "stroke-width", "text-anchor", "text-decoration", "text-rendering",
            "transform-origin", "unicode-bidi", "vector-effect", "visibility", "white-space", "word-spacing", "writing-mode");

    private static final List<String> FORBIDDEN_IN_VALUES = List.of("image-set(", "src(", "expression(", "@import");

    public void validate(String svg) throws ValidationException {
        if (svg == null || svg.isBlank()) {
            throw new ValidationException("SVG content must not be empty");
        }
        if (svg.getBytes(StandardCharsets.UTF_8).length > MAX_SVG_BYTES) {
            throw new ValidationException("SVG content exceeds maximum size of " + MAX_SVG_BYTES + " bytes");
        }

        Document document = parse(svg);
        if (!"1.0".equals(document.getXmlVersion())) {
            throw new ValidationException("SVG content must be XML version 1.0");
        }
        Element root = document.getDocumentElement();
        if (!"svg".equals(root.getLocalName())
                || (root.getNamespaceURI() != null && !SVG_NAMESPACE.equals(root.getNamespaceURI()))) {
            throw new ValidationException("Root element must be an svg element in the SVG namespace");
        }
        checkNodes(document, root.getNamespaceURI() == null);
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

    /** Checks every node of the document, in document order. Not recursive, so the nesting cannot exhaust the stack. */
    private void checkNodes(Document document, boolean withoutNamespace) {
        int depth = 0;
        Node node = document.getFirstChild();
        while (node != null) {
            if (node instanceof Element && depth >= MAX_DEPTH) {
                throw new ValidationException("SVG elements must not be nested deeper than " + MAX_DEPTH + " levels");
            }
            checkNode(node, withoutNamespace);
            if (node.getFirstChild() != null) {
                depth++;
                node = node.getFirstChild();
                continue;
            }
            while (node != null && node.getNextSibling() == null) {
                node = node.getParentNode();
                depth--;
            }
            node = node == null ? null : node.getNextSibling();
        }
    }

    private void checkNode(Node node, boolean withoutNamespace) {
        switch (node.getNodeType()) {
            case Node.ELEMENT_NODE -> checkElement((Element) node, withoutNamespace);
            case Node.TEXT_NODE -> {
                // Any text is allowed. That of a style element is checked with the element
            }
            case Node.COMMENT_NODE -> checkComment((Comment) node);
            case Node.CDATA_SECTION_NODE -> throw new ValidationException("SVG must not contain CDATA sections");
            case Node.PROCESSING_INSTRUCTION_NODE ->
                    throw new ValidationException("SVG must not contain the processing instruction " + node.getNodeName());
            default -> throw new ValidationException("SVG must not contain " + node.getNodeName());
        }
    }

    /** An HTML parser takes these as complete comments, and the rest of the comment as content. */
    private static void checkComment(Comment comment) {
        String text = comment.getData();
        if (text.startsWith(">") || text.startsWith("->")) {
            throw new ValidationException("SVG must not contain comments that start with > or ->");
        }
    }

    private void checkElement(Element element, boolean withoutNamespace) {
        String name = element.getLocalName();
        String namespace = element.getNamespaceURI();
        boolean allowedNamespace = SVG_NAMESPACE.equals(namespace) || (namespace == null && withoutNamespace);
        if (!allowedNamespace || element.getPrefix() != null || !ALLOWED_ELEMENTS.contains(name)) {
            throw new ValidationException("SVG must not contain " + element.getTagName() + " elements"
                    + (allowedNamespace ? "" : " of the namespace " + namespace));
        }

        if (TEXT_ONLY_ELEMENTS.contains(name)) {
            for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element) {
                    throw new ValidationException("SVG " + name + " elements must only contain text");
                }
            }
        }
        if ("style".equals(name)) {
            checkValue(element.getTextContent(), "style elements");
        }

        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            checkAttribute((Attr) attributes.item(i));
        }
    }

    private void checkAttribute(Attr attribute) {
        String name = attribute.getLocalName();
        String namespace = attribute.getNamespaceURI();
        boolean allowed = switch (namespace) {
            case null -> ALLOWED_ATTRIBUTES.contains(name);
            case XMLConstants.XMLNS_ATTRIBUTE_NS_URI -> true;
            case XMLConstants.XML_NS_URI -> "space".equals(name) || "lang".equals(name);
            case XLINK_NAMESPACE -> "href".equals(name);
            default -> false;
        };
        if (!allowed) {
            throw new ValidationException("SVG must not contain the attribute " + attribute.getName());
        }
        if ("href".equals(name) && !attribute.getValue().trim().startsWith("#")) {
            throw new ValidationException("SVG must only contain internal references (#...) in " + attribute.getName());
        }
        checkValue(attribute.getValue(), attribute.getName());
    }

    /** Checks an attribute value or a style sheet. Most attributes are CSS properties too, so all are held to the same rules. */
    private static void checkValue(String value, String where) {
        if (value.indexOf('\\') >= 0) {
            throw new ValidationException("SVG must not contain backslashes (CSS escapes) in " + where);
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.replaceAll("[\\s\\p{Cntrl}]", "").contains("javascript:")) {
            throw new ValidationException("SVG must not contain javascript: in " + where);
        }
        for (String forbidden : FORBIDDEN_IN_VALUES) {
            if (lower.contains(forbidden)) {
                throw new ValidationException("SVG must not contain " + forbidden + " in " + where);
            }
        }
        for (int index = lower.indexOf("url("); index >= 0; index = lower.indexOf("url(", index + 1)) {
            String argument = lower.substring(index + "url(".length()).stripLeading();
            if (argument.startsWith("\"") || argument.startsWith("'")) {
                argument = argument.substring(1);
            }
            if (!argument.startsWith("#")) {
                throw new ValidationException("SVG must only contain internal url(#...) references in " + where);
            }
        }
    }
}
