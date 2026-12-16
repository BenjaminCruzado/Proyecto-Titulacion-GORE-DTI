package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;

class AuthRepositoryTest {
    @Test void passwordInicialSeActualizaAtomicamenteSoloEnFuncionarioActivoDelDtiSinHash() {
        JpaQueryExecutor jpa = mock(JpaQueryExecutor.class);
        new AuthRepository(jpa).setInitialPassword(8, "$2a$12$bcrypt");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).update(sql.capture(), eq("$2a$12$bcrypt"), eq(8));
        assertTrue(sql.getValue().contains("id_unidad_org=10"));
        assertTrue(sql.getValue().contains("estado_operativo='Activo'"));
        assertTrue(sql.getValue().contains("password_hash IS NULL"));
        assertTrue(sql.getValue().contains("vinculo_institucional='PRACTICANTE'"));
        assertTrue(sql.getValue().contains("rol_sistema='JefeDTI'"));
    }
}
