package org.rutebanken.sobek.image;

import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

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
    void acceptsHarmlessAnimate() {
        assertAccepted("<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"1\"><animate attributeName=\"opacity\" from=\"0\" to=\"1\" dur=\"1s\"/></circle></svg>");
    }
}
