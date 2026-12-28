package org.rutebanken.sobek.image;

import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SvgValidatorTest {

    private static final String VALID = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle r=\"4\"/></svg>";

    private final SvgValidator validator = new SvgValidator();

    private void assertRejected(String svg) {
        assertThrows(ValidationException.class, () -> validator.validate(svg));
    }

    private void assertAccepted(String svg) {
        assertDoesNotThrow(() -> validator.validate(svg));
    }

    @Test
    void acceptsPlainSvg() {
        assertAccepted(VALID);
    }

    @Test
    void acceptsXmlDeclarationAndComment() {
        assertAccepted("<?xml version=\"1.0\"?><!-- a comment -->" + VALID);
    }

    @Test
    void acceptsSvgWithoutNamespace() {
        assertAccepted("<svg viewBox=\"0 0 10 10\"><circle r=\"4\"/></svg>");
    }

    @Test
    void acceptsInternalHref() {
        assertAccepted("<svg xmlns=\"http://www.w3.org/2000/svg\"><use href=\"#a\"/></svg>");
    }

    @Test
    void acceptsInternalXlinkHref() {
        assertAccepted("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\"><use xlink:href=\"#a\"/></svg>");
    }

    @Test
    void acceptsInternalUrlReference() {
        assertAccepted("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"4\" fill=\"url(#grad)\"/></svg>");
    }

    @Test
    void acceptsInternalUrlInStyle() {
        assertAccepted("<svg xmlns=\"http://www.w3.org/2000/svg\"><style>.a{fill:url('#g')}</style><circle style=\"fill:url(#g)\" r=\"1\"/></svg>");
    }

    @Test
    void acceptsExactlyMaxSize() {
        assertAccepted(padTo(MAX_BYTES));
    }

    private static final int MAX_BYTES = SvgValidator.MAX_SVG_BYTES;

    @Test
    void maxSizeConstantIs100KiB() {
        assertEquals(102400, SvgValidator.MAX_SVG_BYTES);
    }

    @Test
    void rejectsOneByteOverMaxSize() {
        assertRejected(padTo(MAX_BYTES + 1));
    }

    private static String padTo(int bytes) {
        // "<svg/>" plus a comment "<!--" + padding + "-->"
        String prefix = "<svg/><!--";
        String suffix = "-->";
        int padding = bytes - prefix.length() - suffix.length();
        String result = prefix + "a".repeat(padding) + suffix;
        assertEquals(bytes, result.getBytes(StandardCharsets.UTF_8).length);
        return result;
    }

    @Test
    void rejectsNull() {
        assertRejected(null);
    }

    @Test
    void rejectsBlank() {
        assertRejected("   ");
    }

    @Test
    void rejectsMalformedXml() {
        assertRejected("<svg><circle></svg>");
    }

    @Test
    void rejectsNonSvgRoot() {
        assertRejected("<html><body/></html>");
    }

    @Test
    void rejectsWrongNamespace() {
        assertRejected("<svg xmlns=\"http://example.com/x\"/>");
    }

    @Test
    void rejectsDoctype() {
        assertRejected("<!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" \"http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd\"><svg/>");
    }

    @Test
    void rejectsEntityDeclaration() {
        assertRejected("<!DOCTYPE svg [<!ENTITY x \"y\">]><svg>&x;</svg>");
    }

    @Test
    void rejectsScriptElement() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>");
    }

    @Test
    void rejectsForeignObject() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><foreignObject/></svg>");
    }

    @Test
    void rejectsEventHandlerAttribute() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle onclick=\"x\"/></svg>");
    }

    @Test
    void rejectsUpperCaseEventHandlerAttribute() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle ONCLICK=\"x\"/></svg>");
    }

    @Test
    void rejectsJavascriptXlinkHref() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\"><a xlink:href=\" javascript:alert(1)\"/></svg>");
    }

    @Test
    void rejectsExternalHref() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><image href=\"http://a/b.svg\"/></svg>");
    }

    @Test
    void rejectsDataUriHref() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><image href=\"data:image/png;base64,AA==\"/></svg>");
    }

    @Test
    void rejectsStyleImport() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><style>@import url(http://a/b.css);</style></svg>");
    }

    @Test
    void rejectsStyleElementExternalUrl() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><style>.a{fill:URL( \"http://a/b\" )}</style></svg>");
    }

    @Test
    void rejectsStyleAttributeExternalUrl() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle style=\"fill:url(http://a/b)\"/></svg>");
    }

    @Test
    void rejectsEscapedUrlInStyleElement() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><style>.a{fill:u\\72l(http://evil/x)}</style></svg>");
    }

    @Test
    void rejectsEscapedImportInStyleElement() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><style>@\\69mport \"http://evil/x.css\";</style></svg>");
    }

    @Test
    void rejectsEscapeInStyleAttribute() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle style=\"fill:u\\72l(http://evil/x)\"/></svg>");
    }

    @Test
    void rejectsImageSetInStyle() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle style=\"background:IMAGE-SET(x 1x)\"/></svg>");
    }

    @Test
    void rejectsSetAnimatingHref() {
        assertRejected("<a xmlns=\"http://www.w3.org/2000/svg\"><set attributeName=\"href\" to=\"javascript:alert(1)\"/><text>x</text></a>".replace("<a ", "<svg ").replace("</a>", "</svg>"));
    }

    @Test
    void rejectsAnimateAnimatingXlinkHref() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><a><animate attributeName=\" xlink:HREF \" values=\"javascript:alert(1)\"/></a></svg>");
    }

    @Test
    void rejectsAnimationElementsEvenWhenHarmless() {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"1\"><animate attributeName=\"opacity\" from=\"0\" to=\"1\" dur=\"1s\"/></circle></svg>");
    }

    /**
     * Each of these is well-formed XML that runs a script, or loads something external, when the SVG is inlined in an HTML
     * page (whose parser sees another tree than the XML parser) or is opened as a document of its own.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            // Breaking out of a comment, a processing instruction and a CDATA section
            "<!--><img src=\"x\" onerror=\"alert(1)\">-->",
            "<!---><img src=\"x\" onerror=\"alert(1)\">-->",
            "<?x ><img src=\"x\" onerror=\"alert(1)\">?>",
            "<title><p><![CDATA[><img src=\"x\" onerror=\"alert(1)\">]]></p></title>",
            "<title><![CDATA[><img src=\"x\" onerror=\"alert(1)\">]]></title>",
            "<text><![CDATA[harmless]]></text>",
            // HTML in title and desc, which are HTML in an HTML page
            "<title><iframe src=\"javascript:alert(1)\"></iframe></title>",
            "<title><iframe srcdoc=\"&lt;script&gt;alert(1)&lt;/script&gt;\"></iframe></title>",
            "<title><style>.a{fill:red}</style></title>",
            "<desc><g/></desc>",
            "<iframe xmlns=\"http://www.w3.org/1999/xhtml\" src=\"javascript:alert(1)\"/>",
            "<g xmlns=\"http://www.w3.org/1999/xhtml\"/>",
            "<g xmlns=\"\"/>",
            // Links and animation, in any case
            "<a HREF=\"javascript:alert(1)\"><text>x</text></a>",
            "<a href=\"#a\"><text>x</text></a>",
            "<a><SET attributeName=\"href\" to=\"javascript:alert(1)\"/></a>",
            "<set attributeName=\"style\" to=\"fill:url(http://evil/x)\"/>",
            "<set attributeName=\"fill\" to=\"url(http://evil/x)\"/>",
            "<set attributeName=\"filter\" to=\"url(http://evil/x)\"/>",
            "<animateTransform attributeName=\"transform\"/>",
            "<animateMotion/>",
            "<discard/>",
            // Elements that are not allowed, also in another case
            "<SCRIPT>alert(1)</SCRIPT>",
            "<foreignobject/>",
            "<img src=\"x\"/>",
            "<image href=\"#a\"/>",
            "<handler/>",
            "<listener/>",
            "<unknown/>",
            // Attributes that are not allowed, also in another case
            "<use HREF=\"#a\"/>",
            "<use href=\"http://evil/x.svg#a\"/>",
            "<g src=\"x\"/>",
            "<g srcdoc=\"x\"/>",
            "<g formaction=\"x\"/>",
            "<g action=\"x\"/>",
            "<g data=\"x\"/>",
            "<g STYLE=\"fill:red\"/>",
            "<g xml:base=\"http://evil/\"><use href=\"#a\"/></g>",
            "<g xmlns:e=\"http://example.com/e\" e:label=\"x\"/>",
            // Unsafe values in any attribute
            "<circle fill=\"url(http://evil/x)\"/>",
            "<circle fill=\"URL( 'http://evil/x' )\"/>",
            "<circle fill=\"url(#ok) url(//evil/x)\"/>",
            "<circle fill=\"u\\72l(http://evil/x)\"/>",
            "<circle fill=\"image-set('http://evil/x' 1x)\"/>",
            "<circle fill=\"src('http://evil/x')\"/>",
            "<circle id=\"java&#10;SCRIPT :alert(1)\"/>",
            "<circle style=\"width:expression(alert(1))\"/>",
            "<circle style=\"@import 'http://evil/x.css'\"/>",
            "<style>@im<!-- x -->port 'http://evil/x.css';</style>",
            "<style><g/></style>",
    })
    void rejectsUnsafeContent(String content) {
        assertRejected("<svg xmlns=\"http://www.w3.org/2000/svg\">" + content + "</svg>");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<?xml-stylesheet href=\"http://evil/x.css\"?>",
            "<!--><img src=\"x\" onerror=\"alert(1)\">-->",
    })
    void rejectsUnsafeContentBeforeAndAfterTheRoot(String content) {
        assertRejected(content + VALID);
        assertRejected(VALID + content);
    }

    /** An HTML parser does not know the prefix, so it reads the content as HTML, where the style element ends in the comment. */
    @Test
    void rejectsPrefixedElements() {
        assertRejected("<s:svg xmlns:s=\"http://www.w3.org/2000/svg\"/>");
        assertRejected("<s:svg xmlns:s=\"http://www.w3.org/2000/svg\" xmlns=\"http://www.w3.org/2000/svg\"><style><!-- </style>"
                + "<img src=\"x\" onerror=\"alert(1)\"> --></style></s:svg>");
    }

    /** XML 1.1 has line breaks that are not white space in HTML, where the attribute below is a part of the element name. */
    @Test
    void rejectsXml11() {
        assertRejected("<?xml version=\"1.1\"?><svg xmlns=\"http://www.w3.org/2000/svg\"><g\u0085id=\"x/onfocus=alert(1) \"/></svg>");
        assertRejected("<?xml version=\"1.1\"?>" + VALID);
    }

    @Test
    void acceptsCommentsBeforeInsideAndAfterTheRoot() {
        assertAccepted("<!-- before --><svg xmlns=\"http://www.w3.org/2000/svg\"><!-- <path d=\"M0 0\"/> --><title>A<!-- in title --></title></svg><!-- after -->");
    }

    @Test
    void depthIsLimited() {
        assertAccepted(nested(SvgValidator.MAX_DEPTH));
        assertRejected(nested(SvgValidator.MAX_DEPTH + 1));
        assertRejected(nested(14000));
    }

    /** An svg with the given element depth, the root included. */
    private static String nested(int depth) {
        return "<svg>" + "<g>".repeat(depth - 1) + "</g>".repeat(depth - 1) + "</svg>";
    }

    @Test
    void acceptsRealisticIcon() {
        assertAccepted("""
                <?xml version="1.0" encoding="UTF-8" standalone="no"?>
                <!-- Generator: an editor -->
                <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" version="1.1" id="Layer_1"
                     x="0px" y="0px" width="24" height="24" viewBox="0 0 24 24" fill="none" xml:space="preserve"
                     role="img" aria-labelledby="t" preserveAspectRatio="xMidYMid meet">
                  <title id="t">Seat &amp; table &lt;2&gt;</title>
                  <desc>A seat</desc>
                  <metadata>Entur</metadata>
                  <style type="text/css">.st0{fill:#FF5959;stroke:url(#grad);} .st1 > .a{opacity:.5}</style>
                  <defs>
                    <linearGradient id="grad" x1="0" y1="0" x2="1" y2="1" gradientUnits="userSpaceOnUse" gradientTransform="rotate(45)">
                      <stop offset="0" stop-color="#fff"/><stop offset="100%" stop-color="#000" stop-opacity=".5"/>
                    </linearGradient>
                    <radialGradient id="r" cx="5" cy="5" r="3" fx="4" fy="4" spreadMethod="pad" xlink:href="#grad"/>
                    <clipPath id="c" clipPathUnits="userSpaceOnUse"><rect width="24" height="24" rx="2" ry="2"/></clipPath>
                    <mask id="m" maskUnits="userSpaceOnUse" style="mask-type:luminance"><path d="M0 0h24v24H0z" fill="white"/></mask>
                    <pattern id="p" patternUnits="userSpaceOnUse" width="2" height="2"><circle cx="1" cy="1" r="1"/></pattern>
                    <marker id="arrow" markerWidth="4" markerHeight="4" refX="2" refY="2" orient="auto"><path d="M0,0 L4,2 L0,4 z"/></marker>
                    <filter id="f" x="-10%" y="-10%" filterUnits="userSpaceOnUse" color-interpolation-filters="sRGB">
                      <feFlood flood-opacity="0" result="bg"/>
                      <feColorMatrix in="SourceAlpha" type="matrix" values="0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 127 0"/>
                      <feOffset dx="1" dy="1"/><feGaussianBlur stdDeviation="2"/>
                      <feComposite in2="hardAlpha" operator="arithmetic" k2="-1" k3="1"/>
                      <feBlend mode="normal" in="SourceGraphic" in2="bg"/>
                      <feMerge><feMergeNode/><feMergeNode in="SourceGraphic"/></feMerge>
                    </filter>
                    <symbol id="s" viewBox="0 0 4 4"><ellipse cx="2" cy="2" rx="2" ry="1"/></symbol>
                  </defs>
                  <g class="st0" data-name="Layer 1" transform="translate(1 1)" clip-path="url(#c)" mask="url(#m)" filter="url(#f)">
                    <path fill-rule="evenodd" clip-rule="evenodd" d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10z" stroke="currentColor"
                          stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" stroke-dasharray="1 2"/>
                    <line x1="0" y1="0" x2="4" y2="4" marker-end="url(#arrow)"/>
                    <polyline points="0,0 1,1"/><polygon points="0,0 1,1 1,0" fill="url('#p')"/>
                    <use href="#s" x="1" y="1" width="4" height="4"/>
                    <text x="1" y="2" font-family="Arial, sans-serif" font-size="4" text-anchor="middle"><tspan dx="1" dy="1">WC</tspan></text>
                    <switch><g systemLanguage="nb"/><g/></switch>
                  </g>
                </svg>
                """);
    }
}
