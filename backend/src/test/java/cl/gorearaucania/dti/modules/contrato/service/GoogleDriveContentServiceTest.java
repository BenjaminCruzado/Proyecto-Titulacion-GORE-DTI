package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.PaginaContenido;
import cl.gorearaucania.dti.modules.contrato.repository.GoogleDriveCredentialRepository;
import cl.gorearaucania.dti.modules.contrato.repository.GoogleDriveCredentialRepository.Credential;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class GoogleDriveContentServiceTest {
    private GoogleDriveService service;
    private GoogleDriveCredentialRepository repository;
    private GoogleDriveTokenCipher cipher;
    private MockRestServiceServer server;

    @BeforeEach void setUp() {
        repository = mock(GoogleDriveCredentialRepository.class);
        cipher = mock(GoogleDriveTokenCipher.class);
        byte[] encryptedToken = new byte[] { 1 };
        Credential credential = new Credential("dti@gorearaucania.cl", encryptedToken,
                "https://www.googleapis.com/auth/drive.readonly", "CONECTADO", "v1", null, null);
        when(repository.find(27)).thenReturn(Optional.of(credential));
        when(cipher.decrypt(encryptedToken)).thenReturn("stored-refresh-token");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GoogleDriveService(repository, cipher, builder.build());
        ReflectionTestUtils.setField(service, "clientId", "test-client");
        ReflectionTestUtils.setField(service, "clientSecret", "test-secret");
        ReflectionTestUtils.setField(service, "rootId", "root");
    }

    @AfterEach void verifyRequests() { server.verify(); }

    @Test void listsMixedChildrenOnePageAndReturnsNextPageToken() {
        expectRefresh();
        expectRoot();
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files?")))
                .andExpect(request -> assertTrue(request.getURI().getRawQuery().contains("q='root'%20in%20parents")))
                .andExpect(queryParam("pageSize", "2"))
                .andExpect(queryParam("pageToken", "opaque-page-token"))
                .andExpect(queryParam("corpora", "user"))
                .andRespond(withSuccess("""
                        {"files":[
                          {"id":"folder-1","name":"Expediente","mimeType":"application/vnd.google-apps.folder","parents":["root"]},
                          {"id":"pdf-1","name":"bases.pdf","mimeType":"application/pdf","modifiedTime":"2026-03-01T10:00:00Z","size":"2048","parents":["root"]},
                          {"id":"shortcut-1","name":"Acceso directo","mimeType":"application/vnd.google-apps.shortcut","parents":["root"],"shortcutDetails":{"targetMimeType":"application/vnd.google-apps.folder"}},
                          {"id":"google-doc","name":"Documento nativo","mimeType":"application/vnd.google-apps.document","parents":["root"]}
                        ],"nextPageToken":"next-page","incompleteSearch":false}
                        """, MediaType.APPLICATION_JSON));

        PaginaContenido page = service.content(27, null, 2, "opaque-page-token");
        assertEquals("LICITACION", page.carpetaActual().nombre());
        assertEquals(1, page.ruta().size());
        assertEquals("next-page", page.nextPageToken());
        assertEquals(4, page.elementos().size());
        assertTrue(page.elementos().get(0).carpeta());
        assertEquals("2048", page.elementos().get(1).tamanoBytes());
        assertTrue(page.elementos().get(2).accesoDirecto());
        assertEquals("application/vnd.google-apps.folder", page.elementos().get(2).tipoDestinoAccesoDirecto());
        assertEquals("application/vnd.google-apps.document", page.elementos().get(3).tipoMime());
    }

    @Test void allowsNestedFolderOnlyAfterVerifyingItsParentChainToRoot() {
        expectRefresh();
        expectRoot();
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/nested-folder?")))
                .andRespond(withSuccess("""
                        {"id":"nested-folder","name":"Subcarpeta","mimeType":"application/vnd.google-apps.folder","parents":["parent-folder"]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/parent-folder?")))
                .andRespond(withSuccess("""
                        {"id":"parent-folder","name":"Nivel intermedio","mimeType":"application/vnd.google-apps.folder","parents":["root"]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files?")))
                .andExpect(request -> assertTrue(request.getURI().getRawQuery().contains("q='nested-folder'%20in%20parents")))
                .andExpect(queryParam("pageSize", "25"))
                .andRespond(withSuccess("""
                        {"files":[],"incompleteSearch":false}
                        """, MediaType.APPLICATION_JSON));

        PaginaContenido page = service.content(27, "nested-folder", 25, null);
        assertEquals(3, page.ruta().size());
        assertEquals("LICITACION", page.ruta().get(0).nombre());
        assertEquals("Nivel intermedio", page.ruta().get(1).nombre());
        assertEquals("Subcarpeta", page.carpetaActual().nombre());
    }

    @Test void rejectsFoldersOutsideRootAndNeverListsTheirContents() {
        expectRefresh();
        expectRoot();
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/foreign-folder?")))
                .andRespond(withSuccess("""
                        {"id":"foreign-folder","name":"Fuera","mimeType":"application/vnd.google-apps.folder","parents":["foreign-parent"]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/foreign-parent?")))
                .andRespond(withSuccess("""
                        {"id":"foreign-parent","name":"Otra raíz","mimeType":"application/vnd.google-apps.folder","parents":[]}
                        """, MediaType.APPLICATION_JSON));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.content(27, "foreign-folder", 100, null));
        assertEquals(400, error.getStatusCode().value());
    }

    @Test void rejectsFileIdsAsNavigationTargets() {
        expectRefresh();
        expectRoot();
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/not-a-folder?")))
                .andRespond(withSuccess("""
                        {"id":"not-a-folder","name":"archivo.pdf","mimeType":"application/pdf","parents":["root"]}
                        """, MediaType.APPLICATION_JSON));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.content(27, "not-a-folder", 100, null));
        assertEquals(400, error.getStatusCode().value());
    }

    @Test void rejectsShortcutTargetsInsteadOfNavigatingToTheirDestination() {
        expectRefresh();
        expectRoot();
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/shortcut-id?")))
                .andRespond(withSuccess("""
                        {"id":"shortcut-id","name":"Acceso directo","mimeType":"application/vnd.google-apps.shortcut","parents":["root"],"shortcutDetails":{"targetId":"outside-target","targetMimeType":"application/vnd.google-apps.folder"}}
                        """, MediaType.APPLICATION_JSON));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.content(27, "shortcut-id", 100, null));
        assertEquals(400, error.getStatusCode().value());
    }

    private void expectRefresh() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"access_token":"temporary-access","expires_in":3600}
                        """, MediaType.APPLICATION_JSON));
    }

    private void expectRoot() {
        server.expect(requestTo(startsWith("https://www.googleapis.com/drive/v3/files/root?")))
                .andRespond(withSuccess("""
                        {"id":"root","name":"LICITACION","mimeType":"application/vnd.google-apps.folder"}
                        """, MediaType.APPLICATION_JSON));
    }
}
