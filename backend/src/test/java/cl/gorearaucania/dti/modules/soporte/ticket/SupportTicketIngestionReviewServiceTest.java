package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.IngestionReviewDecision;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SupportTicketIngestionReviewServiceTest {
    private SupportTicketLabelSyncRepository repository;
    private SupportTicketRepository tickets;
    private SupportTicketIngestionReviewService service;

    @BeforeEach void setUp(){repository=mock(SupportTicketLabelSyncRepository.class);when(repository.associateManualTicket(anyLong(),anyLong(),anyLong())).thenReturn(1);tickets=mock(SupportTicketRepository.class);var coordinator=mock(SupportTicketMaintenanceCoordinator.class);when(coordinator.tryWithWriterTransactionLock(any())).thenReturn(true);service=new SupportTicketIngestionReviewService(repository,mock(SupportTicketLabelSyncService.class),coordinator,mock(cl.gorearaucania.dti.common.persistence.JpaQueryExecutor.class),tickets);}

    @Test void associationStoresActorAndRoutesMessageThroughExistingProcessor(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("REVISION_MANUAL",null,true,true,null)));
        when(tickets.findUniqueRequesterId("original@example.org")).thenReturn(null);
        when(repository.ticketIdForCode("TK260124")).thenReturn(124L);
        var result=service.decide(7,42,new IngestionReviewDecision("ASOCIAR_TICKET",null,"TK260124"));
        assertEquals("PENDIENTE",result.processingStatus());verify(repository).setConversationTicket(9,124L);verify(repository).setMessagePendingForReview(7);
        verify(repository).appendReviewEvent(7,"ASOCIAR_TICKET","Conversación histórica",null,42,124L,"REVISION_MANUAL","PENDIENTE");
    }

    @Test void explicitlyConfirmedNewTicketUsesExistingTicketCreationProcessorPath(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("REVISION_MANUAL",null,true,true,null)));
        when(tickets.findUniqueRequesterId("original@example.org")).thenReturn(null);
        when(tickets.nextTicketCode()).thenReturn("TK261201");when(tickets.createTicket("TK261201","original@example.org","Asunto","thread-original",null)).thenReturn(501L);when(repository.associateManualTicket(7,9,501)).thenReturn(1);
        service.decide(7,42,new IngestionReviewDecision("CREAR_TICKET",null,null));
        verify(tickets).insertManualCreationAudit(501,42,"gmail-id");verify(repository).enqueueMessage(7,"PROCESADO");
        verify(repository).appendReviewEvent(7,"CREAR_TICKET","Conversación histórica",null,42,501L,"REVISION_MANUAL","PROCESADO");
    }

    @Test void cannotCreateNewTicketUnlessAmbiguousCodesRequireThatDecision(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("FALLIDO",null,false,false,null)));
        assertThrows(ResponseStatusException.class,()->service.decide(7,42,new IngestionReviewDecision("CREAR_TICKET",null,null)));
        verify(repository,never()).associateManualTicket(anyLong(),anyLong(),anyLong());
    }

    @Test void manualCreationLinksTheExistingMessageAndReturnsCreatedCode(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("REVISION_MANUAL",null,false,false,null)));
        when(tickets.findUniqueRequesterId("sender@example.org")).thenReturn(null);
        when(tickets.nextTicketCode()).thenReturn("TK261202");when(tickets.createTicket("TK261202","sender@example.org","Asunto editado","thread-original",null)).thenReturn(502L);when(repository.associateManualTicket(7,9,502)).thenReturn(1);
        var result=service.createTicket(7,42,new SupportTicketDtos.ManualTicketCreateRequest("sender@example.org","Asunto editado"));
        assertEquals("TK261202",result.ticketCode());assertEquals("PROCESADO",result.processingStatus());
        verify(repository).associateManualTicket(7,9,502);verify(repository).enqueueMessage(7,"PROCESADO");verify(tickets).insertManualCreationAudit(502,42,"gmail-id");
    }

    @Test void manualCreationRejectsDuplicateOrAlreadyAssociatedMessages(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("PROCESADO",null,false,false,501L)));
        assertThrows(ResponseStatusException.class,()->service.createTicket(7,42,new SupportTicketDtos.ManualTicketCreateRequest("sender@example.org","Asunto")));
        verify(tickets,never()).nextTicketCode();
    }

    @Test void discardRequiresReasonAndQueuesDiscardedLabel(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("FALLIDO",null,false,false,null)));
        assertThrows(ResponseStatusException.class,()->service.decide(7,42,new IngestionReviewDecision("DESCARTAR","  ",null)));
        verify(repository,never()).discardReview(7);
        var result=service.decide(7,42,new IngestionReviewDecision("DESCARTAR","No corresponde a soporte",null));
        assertEquals("DESCARTADO",result.processingStatus());verify(repository).discardReview(7);verify(repository).appendManualDiscardDecision(7,"DESCARTAR","Error temporal","No corresponde a soporte",42,null,"FALLIDO","DESCARTADO",true);
    }

    @Test void historicalIgnoreActionRetainsDiscardSemanticsForCompatibility(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("FALLIDO",null,false,false,null)));
        var result=service.decide(7,42,new IngestionReviewDecision("IGNORAR","Motivo",null));
        assertEquals("DESCARTADO",result.processingStatus());verify(repository).discardReview(7);verify(repository).appendManualDiscardDecision(7,"IGNORAR","Error temporal","Motivo",42,null,"FALLIDO","DESCARTADO",false);
    }

    @Test void legacyConfirmationIsAppendOnlyAndKeepsTheLegacyConversationSuppressed(){
        when(repository.lockReviewMessage(7)).thenReturn(Optional.of(review("REVISION_MANUAL","LEGACY_SUPPRESSED",false,false,124L)));
        service.decide(7,42,new IngestionReviewDecision("OMITIR_LEGACY","Validado con Apps Script",null));
        verify(repository).markLegacyOmitted(7,9);verify(repository).appendReviewEvent(7,"OMITIR_LEGACY","Conversación histórica", "Validado con Apps Script",42,124L,"REVISION_MANUAL","IGNORADO");
    }

    private static SupportTicketLabelSyncRepository.ReviewLock review(String status,String conversationStatus,boolean ambiguous,boolean requiresAssociation,Long ticketId){
        return new SupportTicketLabelSyncRepository.ReviewLock(7,"gmail-id",9,status,"Error temporal",2,
                conversationStatus==null?"REVISION_MANUAL":conversationStatus,ticketId,"Conversación histórica","ENTRANTE","Asunto","Cuerpo","Original <original@example.org>","Outer <outer@example.org>","thread-original",java.time.Instant.parse("2026-12-10T10:00:00Z"),ambiguous,requiresAssociation);
    }
}
