package com.application.multiflix

import com.application.multiflix.data.source.SourceUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceUrlTest {
    private val base = "https://www.pobreflix.here/".toHttpUrl()

    @Test
    fun allowlistAcceptsPublicContentPathsOnly() {
        assertTrue(SourceUrl.isAllowedPath("filmes/duna-parte-dois/"))
        assertTrue(SourceUrl.isAllowedPath("/series/harry-potter/"))
        assertTrue(SourceUrl.isAllowedPath("episodios/harry-potter-temporada-1-episodio-1/"))
        assertTrue(SourceUrl.isAllowedPath("colecao/universo-marvel-mcu/"))
        assertTrue(SourceUrl.isAllowedPath("categorias/acao/"))
        assertTrue(SourceUrl.isAllowedPath("lancamentos/2025/"))
        assertTrue(SourceUrl.isAllowedPath("colecoes/"))

        assertFalse(SourceUrl.isAllowedPath(""))
        assertFalse(SourceUrl.isAllowedPath("wp-json/wp/v2/posts"))
        assertFalse(SourceUrl.isAllowedPath("filmes/../wp-json/wp/v2/posts"))
        assertFalse(SourceUrl.isAllowedPath("?rest_route=/wp/v2/posts"))
        assertFalse(SourceUrl.isAllowedPath("rest_route=/wp/v2/posts"))
        assertFalse(SourceUrl.isAllowedPath("colecoes/pagina-2/"))
        assertFalse(SourceUrl.isAllowedPath("filmes"))
        assertFalse(SourceUrl.isAllowedPath("admin/"))
        assertFalse(SourceUrl.isAllowedPath("wp-content/uploads/a.jpg"))
    }

    @Test
    fun canonicalPathDropsHostSoSavedItemsSurviveDomainChanges() {
        assertEquals(
            "filmes/duna-parte-dois/",
            SourceUrl.canonicalPath(base, "https://www.pobreflix.here/filmes/duna-parte-dois/")
        )
        assertEquals(
            "filmes/duna-parte-dois/",
            SourceUrl.canonicalPath(base, "https://dominio-antigo.example/filmes/duna-parte-dois/")
        )
        assertEquals(
            "filmes/duna-parte-dois/",
            SourceUrl.canonicalPath(base, "/filmes/duna-parte-dois/")
        )
        assertEquals(
            "series/harry-potter/",
            SourceUrl.canonicalPath(base, "https://www.pobreflix.here/series/harry-potter")
        )
        assertNull(SourceUrl.canonicalPath(base, "https://www.pobreflix.here/wp-json/wp/v2/posts"))
        assertNull(SourceUrl.canonicalPath(base, "https://www.pobreflix.here/?rest_route=/wp/v2/posts"))
        assertNull(SourceUrl.canonicalPath(base, "https://www.pobreflix.here/"))
        assertNull(SourceUrl.canonicalPath(base, "javascript:alert(1)"))
        assertNull(SourceUrl.canonicalPath(base, null))
    }

    @Test
    fun canonicalPathHandlesASubPathBase() {
        val subBase = "https://example.com/tv/".toHttpUrl()
        assertEquals("filmes/x/", SourceUrl.canonicalPath(subBase, "https://example.com/tv/filmes/x/"))
        assertEquals("filmes/x/", SourceUrl.canonicalPath(subBase, "filmes/x/"))
        assertEquals("https://example.com/tv/filmes/x/", SourceUrl.absolute(subBase, "filmes/x/"))
    }

    @Test
    fun absoluteAlwaysBuildsAgainstTheActiveBase() {
        assertEquals("https://www.pobreflix.here/filmes/duna-parte-dois/", SourceUrl.absolute(base, "filmes/duna-parte-dois/"))
        assertEquals("https://www.pobreflix.here/", SourceUrl.absolute(base, ""))
        assertNull(SourceUrl.absolute(base, "wp-json/wp/v2/posts"))
        assertNull(SourceUrl.absolute(base, "filmes/../wp-json/"))
        assertNull(SourceUrl.absolute(base, "?rest_route=/wp/v2/posts"))
    }

    @Test
    fun slugValidationIsStrict() {
        assertTrue(SourceUrl.validSlug("acao"))
        assertTrue(SourceUrl.validSlug("ficcao-cientifica"))
        assertTrue(SourceUrl.validSlug("a1"))
        assertFalse(SourceUrl.validSlug(""))
        assertFalse(SourceUrl.validSlug("Acao"))
        assertFalse(SourceUrl.validSlug("-acao"))
        assertFalse(SourceUrl.validSlug("../acao"))
        assertFalse(SourceUrl.validSlug("acao/"))
        assertFalse(SourceUrl.validSlug("a"))
    }
}
