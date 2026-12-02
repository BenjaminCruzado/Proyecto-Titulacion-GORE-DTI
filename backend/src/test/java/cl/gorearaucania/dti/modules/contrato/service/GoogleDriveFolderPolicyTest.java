package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GoogleDriveFolderPolicyTest {
    private static final String ROOT = "licitacion-root";
    private static final String FOLDER = "application/vnd.google-apps.folder";

    @Test void acceptsOnlyDirectSubfoldersAndRejectsFilesShortcutsAndOtherTrees() {
        assertTrue(GoogleDriveService.isDirectChildFolder(Map.of("mimeType", FOLDER, "parents", List.of(ROOT)), ROOT));
        assertFalse(GoogleDriveService.isDirectChildFolder(Map.of("mimeType", "application/pdf", "parents", List.of(ROOT)), ROOT));
        assertFalse(GoogleDriveService.isDirectChildFolder(Map.of("mimeType", "application/vnd.google-apps.shortcut", "parents", List.of(ROOT)), ROOT));
        assertFalse(GoogleDriveService.isDirectChildFolder(Map.of("mimeType", FOLDER, "parents", List.of("other-root")), ROOT));
        assertFalse(GoogleDriveService.isDirectChildFolder(Map.of("mimeType", FOLDER, "parents", List.of()), ROOT));
    }
}
