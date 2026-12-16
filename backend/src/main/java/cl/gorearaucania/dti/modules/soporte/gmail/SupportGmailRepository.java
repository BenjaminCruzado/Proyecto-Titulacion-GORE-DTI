package cl.gorearaucania.dti.modules.soporte.gmail;

import java.util.List;
import java.util.Optional;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Repository;

@Repository
public class SupportGmailRepository {
    private final JpaQueryExecutor jpa;
    public SupportGmailRepository(JpaQueryExecutor jpa) { this.jpa = jpa; }

    public void save(String mailbox, byte[] encryptedRefreshToken) {
        jpa.update("""
                INSERT INTO public.support_gmail_oauth_credential(id,mailbox_email,refresh_token_encrypted)
                VALUES (1,?,?) ON CONFLICT (id) DO UPDATE SET mailbox_email=EXCLUDED.mailbox_email,
                refresh_token_encrypted=EXCLUDED.refresh_token_encrypted,updated_at=NOW()
                """, mailbox, encryptedRefreshToken);
    }

    public Optional<Credential> find() {
        List<Credential> values = jpa.query("SELECT mailbox_email,refresh_token_encrypted,history_id_checkpoint,history_checkpoint_updated_at,reconciliation_start_history_id,reconciliation_page_token,reconciliation_in_progress,history_batch_start_id,history_page_token FROM public.support_gmail_oauth_credential WHERE id=1",
                (rs, row) -> new Credential(rs.getString(1), rs.getBytes(2),rs.getString(3),rs.getString(5),rs.getString(6),rs.getBoolean(7),rs.getString(8),rs.getString(9)));
        return values.stream().findFirst();
    }

    public boolean acquirePollLease(String owner,int seconds) {
        return jpa.update("UPDATE public.support_gmail_oauth_credential SET poll_lease_owner=?,poll_lease_until=NOW()+(? * INTERVAL '1 second') WHERE id=1 AND (poll_lease_until IS NULL OR poll_lease_until<=NOW() OR poll_lease_owner=?)",
                owner,Math.max(30,seconds),owner)==1;
    }
    public void releasePollLease(String owner) { jpa.update("UPDATE public.support_gmail_oauth_credential SET poll_lease_owner=NULL,poll_lease_until=NULL WHERE id=1 AND poll_lease_owner=?",owner); }
    public void renewPollLease(String owner,int seconds) {
        if(jpa.update("UPDATE public.support_gmail_oauth_credential SET poll_lease_until=NOW()+(? * INTERVAL '1 second') WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",Math.max(30,seconds),owner)!=1)
            throw new IllegalStateException("Lease de sincronización Gmail perdido.");
    }
    public void beginReconciliation(String historyId,String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET reconciliation_in_progress=TRUE,reconciliation_start_history_id=?,reconciliation_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",historyId,owner);
    }
    public void advanceReconciliation(String nextPageToken,String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET reconciliation_page_token=? WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",nextPageToken,owner);
    }
    public void restartReconciliationPage(String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET reconciliation_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",owner);
    }
    public void finishReconciliation(String historyId,String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET history_id_checkpoint=?,history_checkpoint_updated_at=NOW(),reconciliation_in_progress=FALSE,reconciliation_start_history_id=NULL,reconciliation_page_token=NULL,history_batch_start_id=NULL,history_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",historyId,owner);
    }
    public void beginHistoryBatch(String startId,String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET history_batch_start_id=?,history_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",startId,owner);
    }
    public void advanceHistoryPage(String nextPageToken,String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET history_page_token=? WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",nextPageToken,owner);
    }
    public void restartHistoryPage(String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET history_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",owner);
    }
    public void finishHistoryBatch(String historyId,String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET history_id_checkpoint=?,history_checkpoint_updated_at=NOW(),history_batch_start_id=NULL,history_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",historyId,owner);
    }
    public void clearCheckpoint(String owner) {
        requireLeaseUpdate("UPDATE public.support_gmail_oauth_credential SET history_id_checkpoint=NULL,history_batch_start_id=NULL,history_page_token=NULL WHERE id=1 AND poll_lease_owner=? AND poll_lease_until>NOW()",owner);
    }
    private void requireLeaseUpdate(String sql,Object... args) {
        if(jpa.update(sql,args)==0)throw new IllegalStateException("Lease de sincronización Gmail perdido.");
    }

    public record Credential(String mailbox, byte[] encryptedRefreshToken,String historyId,String reconciliationStartId,
            String reconciliationPageToken,boolean reconciliationInProgress,String historyBatchStartId,String historyPageToken) {
        public Credential(String mailbox,byte[] encryptedRefreshToken){this(mailbox,encryptedRefreshToken,null,null,null,false,null,null);}
    }
}
