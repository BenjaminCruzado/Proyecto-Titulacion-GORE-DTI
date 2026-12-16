package cl.gorearaucania.dti.security;

import java.time.OffsetDateTime;
import java.util.List;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Repository;

@Repository
public class AuthRepository {
    private final JpaQueryExecutor jpa;
    public AuthRepository(JpaQueryExecutor jpa) { this.jpa = jpa; }

    public EligibleFuncionario eligible(String email) {
        return jpa.query("""
                SELECT id_funcionario, correo_institucional,
                       concat_ws(' ', primer_nombre, segundo_nombre, primer_apellido, segundo_apellido) nombre
                FROM public.funcionario
                WHERE lower(btrim(correo_institucional)) = lower(btrim(?)) AND id_unidad_org = 10
                  AND estado_operativo = 'Activo'::public.funcionario_estado_operativo
                  AND password_hash IS NULL
                """, rs -> rs.next() ? new EligibleFuncionario(rs.getInt("id_funcionario"),
                rs.getString("correo_institucional"), rs.getString("nombre")) : null, email);
    }

    public OffsetDateTime ultimoCodigo(Integer id) {
        List<OffsetDateTime> values = jpa.query("SELECT max(fecha_creacion) FROM public.funcionario_codigo_verificacion WHERE id_funcionario=?",
                (rs, n) -> rs.getObject(1, OffsetDateTime.class), id);
        return values.isEmpty() ? null : values.getFirst();
    }

    public void invalidarCodigos(Integer id) {
        jpa.update("UPDATE public.funcionario_codigo_verificacion SET invalidado_en=NOW() WHERE id_funcionario=? AND usado_en IS NULL AND invalidado_en IS NULL", id);
    }
    public void crearCodigo(Integer id, String hash, OffsetDateTime expires) {
        jpa.update("INSERT INTO public.funcionario_codigo_verificacion(id_funcionario,codigo_hmac,fecha_expiracion) VALUES (?,?,?)", id, hash, expires);
    }

    public Verification latestCode(Integer id) {
        List<Verification> values = jpa.query("""
                SELECT id_codigo,codigo_hmac,fecha_expiracion,intentos,usado_en,invalidado_en
                FROM public.funcionario_codigo_verificacion WHERE id_funcionario=?
                ORDER BY id_codigo DESC LIMIT 1 FOR UPDATE
                """, (rs, n) -> new Verification(rs.getLong("id_codigo"), rs.getString("codigo_hmac"),
                rs.getObject("fecha_expiracion", OffsetDateTime.class), rs.getInt("intentos"),
                rs.getObject("usado_en", OffsetDateTime.class), rs.getObject("invalidado_en", OffsetDateTime.class)), id);
        return values.isEmpty() ? null : values.getFirst();
    }
    public void incrementAttempts(long id) { jpa.update("UPDATE public.funcionario_codigo_verificacion SET intentos=intentos+1 WHERE id_codigo=?", id); }
    public void consume(long id) { jpa.update("UPDATE public.funcionario_codigo_verificacion SET usado_en=NOW() WHERE id_codigo=? AND usado_en IS NULL AND invalidado_en IS NULL", id); }
    public boolean setInitialPassword(Integer id, String hash) {
        return jpa.update("""
                UPDATE public.funcionario SET password_hash=?,
                  rol_sistema=CASE WHEN vinculo_institucional='PRACTICANTE'::public.funcionario_vinculo
                    THEN 'Practicante'::public.funcionario_rol_sistema
                    WHEN rol_sistema='JefeDTI'::public.funcionario_rol_sistema THEN 'JefeDTI'::public.funcionario_rol_sistema
                    ELSE 'PersonalDTI'::public.funcionario_rol_sistema END,
                  fecha_actualizacion=NOW()
                WHERE id_funcionario=? AND id_unidad_org=10
                  AND estado_operativo='Activo'::public.funcionario_estado_operativo AND password_hash IS NULL
                """, hash, id) == 1;
    }

    public void saveGoogleRefreshToken(byte[] encrypted) {
        jpa.update("""
                INSERT INTO public.google_gmail_oauth_credencial(id,refresh_token_cifrado) VALUES (1,?)
                ON CONFLICT (id) DO UPDATE SET refresh_token_cifrado=EXCLUDED.refresh_token_cifrado,fecha_actualizacion=NOW()
                """, encrypted);
    }
    public byte[] googleRefreshToken() {
        List<byte[]> values = jpa.query("SELECT refresh_token_cifrado FROM public.google_gmail_oauth_credencial WHERE id=1",
                (rs, n) -> rs.getBytes(1));
        return values.isEmpty() ? null : values.getFirst();
    }

    public record EligibleFuncionario(Integer id, String email, String name) {}
    public record Verification(long id, String hash, OffsetDateTime expires, int attempts,
                               OffsetDateTime usedAt, OffsetDateTime invalidatedAt) {}
}
