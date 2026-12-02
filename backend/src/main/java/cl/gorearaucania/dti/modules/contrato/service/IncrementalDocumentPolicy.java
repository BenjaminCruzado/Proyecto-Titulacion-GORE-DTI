package cl.gorearaucania.dti.modules.contrato.service;

/** Decides whether a persisted document version needs another AI call. */
public final class IncrementalDocumentPolicy {
    private IncrementalDocumentPolicy() {}

    public static boolean requiresAnalysis(String currentHash, String previousHash, boolean previouslyAnalyzed,
            String extractedText, boolean truncated, String extractionState) {
        if (extractedText == null || extractedText.isBlank() || truncated || extractionState == null
                || extractionState.startsWith("ERROR")) return false;
        return !previouslyAnalyzed || !currentHash.equals(previousHash);
    }
}
