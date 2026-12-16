package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import tools.jackson.databind.ObjectMapper;

class ExpedienteRegistryTraceTest {
    private final JpaNativeQueryExecutor jpa=mock(JpaNativeQueryExecutor.class);
    private final ObjectMapper mapper=new ObjectMapper();
    private final ExpedienteRegistryService service=new ExpedienteRegistryService(jpa,mapper,
            mock(Modulo3Service.class),mock(ExpedienteFolderLockService.class),mock(ExpedienteAnalysisService.class));

    @Test void acceptsOnlyTheSelectedValueAndEvidenceStoredOnTheReferencedProposal(){
        UUID analysis=UUID.randomUUID(),proposal=UUID.randomUUID();
        String original="""
                {"campos":{"nombreLicitacion":{"estado":"CONTRADICTORIO","alternativas":[
                  {"valor":"Licitación A","evidencias":[{"tipo":"EXPLICITA","driveFileId":"drive-1","nombreDocumento":"Bases.pdf","pagina":2,"ubicacion":"Sección 1","fragmento":"Licitación A"}]},
                  {"valor":"Licitación B","evidencias":[{"tipo":"INFERIDA","driveFileId":"drive-2","nombreDocumento":"Anexo.pdf","pagina":4,"ubicacion":"Tabla 3","fragmento":"Licitación B"}]}
                ]}}}
                """;
        doReturn(original).when(jpa).query(anyString(),any(JpaNativeQueryExecutor.ResultExtractor.class),any(Object[].class));
        var trace=mapper.createObjectNode();var field=trace.putObject("nombreLicitacion");field.put("proposalId",proposal.toString());field.put("valorSugerido","Licitación B");
        field.set("evidencias",mapper.readTree("[{\"tipo\":\"INFERIDA\",\"driveFileId\":\"drive-2\",\"nombreDocumento\":\"Anexo.pdf\",\"pagina\":4,\"ubicacion\":\"Tabla 3\",\"fragmento\":\"Licitación B\"}]"));

        assertDoesNotThrow(()->service.validateTrace(analysis,"LICITACION",trace));
    }

    @Test void rejectsEvidenceThatWasNotPartOfTheAiAlternative(){
        UUID analysis=UUID.randomUUID(),proposal=UUID.randomUUID();
        String original="""
                {"campos":{"nombreLicitacion":{"estado":"IDENTIFICADO","alternativas":[
                  {"valor":"Licitación A","evidencias":[{"tipo":"EXPLICITA","driveFileId":"drive-1","nombreDocumento":"Bases.pdf","pagina":2,"ubicacion":null,"fragmento":"Licitación A"}]}
                ]}}}
                """;
        doReturn(original).when(jpa).query(anyString(),any(JpaNativeQueryExecutor.ResultExtractor.class),any(Object[].class));
        var trace=mapper.createObjectNode();var field=trace.putObject("nombreLicitacion");field.put("proposalId",proposal.toString());field.put("valorSugerido","Licitación A");field.set("evidencias",mapper.readTree("[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"forged\",\"nombreDocumento\":\"Otro.pdf\",\"pagina\":9,\"ubicacion\":null,\"fragmento\":\"Licitación A\"}]"));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.validateTrace(analysis,"LICITACION",trace));
    }
}
