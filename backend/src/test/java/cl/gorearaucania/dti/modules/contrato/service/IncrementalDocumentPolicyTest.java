package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class IncrementalDocumentPolicyTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void firstRunCallsAiForAllNewDocumentsAndSecondUnchangedRunCallsItZeroTimes() {
        DocumentAiProvider ai = mock(DocumentAiProvider.class);
        when(ai.analyze(anyString(), anyString(), anyString(), anyString())).thenReturn(emptyResponse());
        List<Document> initial = List.of(new Document("a", "Bases.pdf", "hash-a", false, null),
                new Document("b", "Contrato.docx", "hash-b", false, null));

        assertEquals(2, analyzeChanged(ai, initial));
        verify(ai, times(2)).analyze(anyString(), anyString(), anyString(), anyString());
        clearInvocations(ai);

        // Drive IDs and content hashes remain stable; the display name may change without a new AI call.
        List<Document> unchanged = List.of(new Document("a", "Bases-renombradas.pdf", "hash-a", true, "hash-a"),
                new Document("b", "Contrato.docx", "hash-b", true, "hash-b"));
        assertEquals(0, analyzeChanged(ai, unchanged));
        verifyNoInteractions(ai);
    }

    @Test void onlyNewAndModifiedDocumentsAreSentAndDeletedDocumentsAreNot() {
        DocumentAiProvider ai = mock(DocumentAiProvider.class);
        when(ai.analyze(anyString(), anyString(), anyString(), anyString())).thenReturn(emptyResponse());
        List<Document> current = List.of(new Document("same", "igual.txt", "stable", true, "stable"),
                new Document("new", "nuevo.txt", "new-hash", false, null),
                new Document("changed", "modificado.txt", "new-version", true, "old-version"));

        assertEquals(2, analyzeChanged(ai, current));
        verify(ai, times(2)).analyze(anyString(), anyString(), anyString(), anyString());
        verify(ai, never()).analyze(eq("same"), anyString(), anyString(), anyString());
    }

    @Test void errorsAndTruncatedTextDoNotReachAi() {
        DocumentAiProvider ai = mock(DocumentAiProvider.class);
        assertFalse(IncrementalDocumentPolicy.requiresAnalysis("new", null, false, "texto", true, "EXTRAIDO"));
        assertFalse(IncrementalDocumentPolicy.requiresAnalysis("new", null, false, "texto", false, "ERROR"));
        assertEquals(0, analyzeChanged(ai, List.of(
                new Document("large", "largo.pdf", "hash", false, null, true, "EXTRAIDO"),
                new Document("broken", "roto.pdf", "hash", false, null, false, "ERROR"))));
        verifyNoInteractions(ai);
    }

    private int analyzeChanged(DocumentAiProvider ai, List<Document> documents) {
        int calls = 0;
        for (Document doc : documents) {
            if (!IncrementalDocumentPolicy.requiresAnalysis(doc.hash(), doc.previousHash(), doc.analyzed(),
                    "contenido", doc.truncated(), doc.state())) continue;
            ai.analyze(doc.id(), doc.name(), "text/plain", "contenido");
            calls++;
        }
        return calls;
    }

    private tools.jackson.databind.JsonNode emptyResponse() {
        var node = mapper.createObjectNode(); node.putNull("licitacion"); node.putArray("contratos"); return node;
    }

    private record Document(String id, String name, String hash, boolean analyzed, String previousHash,
            boolean truncated, String state) {
        Document(String id, String name, String hash, boolean analyzed, String previousHash) {
            this(id, name, hash, analyzed, previousHash, false, "EXTRAIDO");
        }
    }
}
