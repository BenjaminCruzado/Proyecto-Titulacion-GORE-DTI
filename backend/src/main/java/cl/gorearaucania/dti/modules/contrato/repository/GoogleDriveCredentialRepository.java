package cl.gorearaucania.dti.modules.contrato.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class GoogleDriveCredentialRepository {
    private final JdbcTemplate jdbc;
    public GoogleDriveCredentialRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<Credential> find(Integer employeeId) {
        List<Credential> rows = jdbc.query("SELECT correo_google,refresh_token_cifrado,scopes,estado,version_clave,fecha_conexion,fecha_actualizacion FROM public.google_drive_credencial WHERE id_funcionario=?",
                (rs, n) -> new Credential(rs.getString(1), rs.getBytes(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getObject(6, OffsetDateTime.class), rs.getObject(7, OffsetDateTime.class)), employeeId);
        return rows.stream().findFirst();
    }

    public void save(Integer employeeId, String email, byte[] encryptedToken, String scopes) {
        jdbc.update("""
                INSERT INTO public.google_drive_credencial(id_funcionario,correo_google,refresh_token_cifrado,scopes)
                VALUES (?,?,?,?)
                ON CONFLICT (id_funcionario) DO UPDATE SET correo_google=EXCLUDED.correo_google,
                  refresh_token_cifrado=CASE WHEN octet_length(EXCLUDED.refresh_token_cifrado)>0
                    THEN EXCLUDED.refresh_token_cifrado ELSE google_drive_credencial.refresh_token_cifrado END,
                  scopes=EXCLUDED.scopes,estado='CONECTADO',fecha_actualizacion=CURRENT_TIMESTAMP
                """, employeeId, email, encryptedToken, scopes);
    }

    public void requireReconnect(Integer employeeId) {
        jdbc.update("UPDATE public.google_drive_credencial SET estado='REQUIERE_RECONEXION',fecha_actualizacion=CURRENT_TIMESTAMP WHERE id_funcionario=?", employeeId);
    }

    public void delete(Integer employeeId) {
        jdbc.update("DELETE FROM public.google_drive_credencial WHERE id_funcionario=?", employeeId);
    }

    public record Credential(String email, byte[] encryptedRefreshToken, String scopes, String status,
                             String keyVersion, OffsetDateTime connectedAt, OffsetDateTime updatedAt) {}
}
