package cl.gorearaucania.dti.modules.contrato.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Miga;

interface DriveProcessingGateway {
    Miga validateFolder(Integer employeeId, String folderId, long deadlineNanos);
    DrivePage listChildren(Integer employeeId, String folderId, String pageToken, int pageSize, long deadlineNanos);
    DownloadedFile download(Integer employeeId, String parentFolderId, DriveEntry entry, long maxBytes, long deadlineNanos)
            throws ProcessingLimitException;

    record DrivePage(List<DriveEntry> entries, String nextPageToken, boolean incompleteSearch) {}
    record DriveEntry(String id, String name, String mimeType, String size, boolean canDownload,
            String modifiedTime, String revisionId, String md5Checksum,String parentFolderId) {
        DriveEntry(String id,String name,String mimeType,String size,boolean canDownload,String modifiedTime,String revisionId,String md5Checksum){this(id,name,mimeType,size,canDownload,modifiedTime,revisionId,md5Checksum,null);}
        DriveEntry(String id,String name,String mimeType,String size,boolean canDownload){this(id,name,mimeType,size,canDownload,null,null,null,null);}
    }
    record DownloadedFile(Path path, String contentMimeType, long actualSize) {}

    final class ProcessingLimitException extends IOException {
        ProcessingLimitException(String message) { super(message); }
    }
}
