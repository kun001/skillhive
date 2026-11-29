package com.iflytek.skillhub.dto.knowledge;

import java.util.List;

/** A cursor page of exact published file versions, without file bytes. */
public record KnowledgeDownloadManifest(List<Entry> items, Long nextAfterId) {
    public record Entry(
            Long documentId,
            int version,
            String fileName,
            List<String> folderPath,
            long sizeBytes,
            String downloadUrl
    ) {}
}
