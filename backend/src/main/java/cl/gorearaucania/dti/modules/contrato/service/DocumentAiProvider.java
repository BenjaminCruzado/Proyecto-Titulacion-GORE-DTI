package cl.gorearaucania.dti.modules.contrato.service;

import tools.jackson.databind.JsonNode;
import java.util.List;

public interface DocumentAiProvider {
    String providerId();
    String modelId();
    JsonNode analyze(String fileId, String fileName, String mimeType, String extractedText);

    /** One logical folder-analysis turn. Implementations must not keep hidden server-side session state. */
    default JsonNode analyzeConversation(List<ConversationMessage> messages) {
        StringBuilder prompt=new StringBuilder();
        for (ConversationMessage message : messages) prompt.append("\n[ ").append(message.role()).append(" ]\n").append(message.content());
        return analyze("folder-context","Expediente", "text/plain", prompt.toString());
    }

    default JsonNode analyzeConversation(List<ConversationMessage> messages,AttemptObserver observer) {
        long sequence=observer.started(1,messages);
        try { JsonNode response=analyzeConversation(messages);observer.completed(sequence,response);return response; }
        catch(RuntimeException e){observer.failed(sequence,e,false);throw e;}
    }

    /** Executes a bounded structured task with an explicit system instruction. */
    default JsonNode analyzeStructured(String systemPrompt,List<ConversationMessage> messages,AttemptObserver observer) {
        var task=new java.util.ArrayList<ConversationMessage>();
        task.add(new ConversationMessage("system",systemPrompt));task.addAll(messages);
        return analyzeConversation(task,observer);
    }

    /** Selects a provider schema contract without coupling the business flow to a vendor adapter. */
    default JsonNode analyzeStructured(String systemPrompt,List<ConversationMessage> messages,
            StructuredOutputContract contract,AttemptObserver observer) {
        // Existing providers may implement only the original structured overload. The selected
        // vendor adapter can override this method to apply a provider-specific schema contract.
        return analyzeStructured(systemPrompt,messages,observer);
    }

    enum StructuredOutputContract { JSON_OBJECT, FOLDER_INCREMENTAL, FOLDER_CONSOLIDATION, SELECTION_CATALOG }

    interface AttemptObserver {
        long started(int attempt,List<ConversationMessage> messages);
        default java.util.UUID analysisId(){return null;}
        default void quotaWaitStarted(String dimension,java.time.Instant resumeAt,boolean waitKnown) {}
        default void quotaWaitStarted(String dimension,java.time.Instant resumeAt,boolean waitKnown,List<ConversationMessage> messages){quotaWaitStarted(dimension,resumeAt,waitKnown);}
        default void quotaWaitEnded() {}
        void completed(long sequence,JsonNode response);
        default void completedWithMetadata(long sequence,JsonNode response,JsonNode safeProviderMetadata){completed(sequence,response);}
        default void validationOutcome(JsonNode safeValidationMetadata) {}
        default void validationFailed(RuntimeException error) {}
        void failed(long sequence,RuntimeException error,boolean willRetry);
        default void failedWithMetadata(long sequence,RuntimeException error,boolean willRetry,JsonNode safeRetryMetadata){failed(sequence,error,willRetry);}
        static AttemptObserver noop(){return new AttemptObserver(){public long started(int n,List<ConversationMessage> m){return n;}public void completed(long s,JsonNode r){}public void failed(long s,RuntimeException e,boolean retry){}};}
    }

    record ConversationMessage(String role,String content) {
        public ConversationMessage {
            if (!List.of("system","user","assistant").contains(role) || content==null)
                throw new IllegalArgumentException("Invalid conversation message");
        }
    }
}
