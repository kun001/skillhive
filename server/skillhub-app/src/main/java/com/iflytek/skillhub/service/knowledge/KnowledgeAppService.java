package com.iflytek.skillhub.service.knowledge;

import com.iflytek.skillhub.domain.audit.AuditDetail;
import com.iflytek.skillhub.domain.audit.AuditLogService;
import com.iflytek.skillhub.domain.knowledge.KnowledgeAccessPolicy;
import com.iflytek.skillhub.domain.knowledge.KnowledgeAttachment;
import com.iflytek.skillhub.domain.knowledge.KnowledgeAttachmentRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeMarkdownPolicy;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBase;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBaseRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBaseStats;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBaseStatus;
import com.iflytek.skillhub.domain.knowledge.KnowledgeContentSearchRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentSummary;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentText;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocument;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentSearch;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentShare;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentShareRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentVersion;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentVersionRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentVersionStatus;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFilePolicy;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFolder;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFolderRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFolderTree;
import com.iflytek.skillhub.domain.knowledge.KnowledgePreviewKind;
import com.iflytek.skillhub.domain.namespace.MemberResourcePolicy;
import com.iflytek.skillhub.domain.namespace.Namespace;
import com.iflytek.skillhub.domain.namespace.NamespaceRepository;
import com.iflytek.skillhub.domain.namespace.NamespaceRole;
import com.iflytek.skillhub.domain.namespace.NamespaceType;
import com.iflytek.skillhub.domain.namespace.SlugValidator;
import com.iflytek.skillhub.domain.shared.exception.DomainBadRequestException;
import com.iflytek.skillhub.domain.shared.exception.DomainConflictException;
import com.iflytek.skillhub.domain.shared.exception.DomainForbiddenException;
import com.iflytek.skillhub.domain.shared.exception.DomainNotFoundException;
import com.iflytek.skillhub.domain.storage.StorageQuotaGuard;
import com.iflytek.skillhub.domain.user.UserAccount;
import com.iflytek.skillhub.domain.user.UserAccountRepository;
import com.iflytek.skillhub.dto.PageResponse;
import com.iflytek.skillhub.dto.knowledge.CreateKnowledgeBaseRequest;
import com.iflytek.skillhub.dto.knowledge.CreateKnowledgeFolderRequest;
import com.iflytek.skillhub.dto.knowledge.KnowledgeBaseResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDocumentDetailResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDocumentResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDocumentSearchHitResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDocumentTextResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDocumentVersionResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDownloadManifest;
import com.iflytek.skillhub.dto.knowledge.KnowledgeFolderPathItem;
import com.iflytek.skillhub.dto.knowledge.KnowledgeFolderResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeUserResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeMarkdownImagesResponse;
import com.iflytek.skillhub.dto.knowledge.KnowledgeShareSettingsResponse;
import com.iflytek.skillhub.dto.VisitorShareExpiration;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeBaseRequest;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeDocumentRequest;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeDocumentShareRequest;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeFolderRequest;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeShareRequest;
import com.iflytek.skillhub.observability.RequestIdAccessor;
import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.service.AuditRequestContext;
import com.iflytek.skillhub.storage.ObjectStorageService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Orchestrates the knowledge file hub: knowledge bases, folders, files, versions and downloads.
 *
 * <p>Access and file rules live in {@link KnowledgeAccessPolicy} and {@link KnowledgeFilePolicy};
 * this service resolves the caller's context, stores file bytes and records audit entries.
 * Callers who are not members of the owning namespace see knowledge resources as not found.</p>
 */
@Service
public class KnowledgeAppService {

    static final String TARGET_BASE = "KNOWLEDGE_BASE";
    static final String TARGET_FOLDER = "KNOWLEDGE_FOLDER";
    static final String TARGET_DOCUMENT = "KNOWLEDGE_DOCUMENT";
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_DISPLAY_NAME_LENGTH = 128;
    private static final int MAX_SEARCH_KEYWORD_LENGTH = 100;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberResourcePolicy memberPolicy;
    private final NamespaceRepository namespaceRepository;
    private final KnowledgeBaseRepository baseRepository;
    private final KnowledgeFolderRepository folderRepository;
    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeDocumentShareRepository documentShares;
    private final KnowledgeDocumentVersionRepository versionRepository;
    private final KnowledgeAttachmentRepository attachmentRepository;
    private final UserAccountRepository userAccountRepository;
    private final KnowledgeAccessPolicy accessPolicy;
    private final KnowledgeFilePolicy filePolicy;
    private final KnowledgeMarkdownPolicy markdownPolicy;
    private final ObjectStorageService storageService;
    private final AuditLogService auditLogService;
    private final RequestIdAccessor requestIdAccessor;
    private final KnowledgeTextService textService;
    private final StorageQuotaGuard storageQuotaGuard;
    private final Clock clock;

    public KnowledgeAppService(NamespaceRepository namespaceRepository,
                               KnowledgeBaseRepository baseRepository,
                               KnowledgeFolderRepository folderRepository,
                               KnowledgeDocumentRepository documentRepository,
                               KnowledgeDocumentVersionRepository versionRepository,
                               KnowledgeAttachmentRepository attachmentRepository,
                               UserAccountRepository userAccountRepository,
                               KnowledgeAccessPolicy accessPolicy,
                               KnowledgeFilePolicy filePolicy,
                               KnowledgeMarkdownPolicy markdownPolicy,
                               ObjectStorageService storageService,
                               AuditLogService auditLogService,
                               RequestIdAccessor requestIdAccessor,
                               MemberResourcePolicy memberPolicy,
                               KnowledgeTextService textService,
                               StorageQuotaGuard storageQuotaGuard,
                               Clock clock,
                               KnowledgeDocumentShareRepository documentShares) {
        this.storageQuotaGuard = storageQuotaGuard == null ? StorageQuotaGuard.UNLIMITED : storageQuotaGuard;
        this.memberPolicy = memberPolicy;
        this.textService = textService;
        this.namespaceRepository = namespaceRepository;
        this.baseRepository = baseRepository;
        this.folderRepository = folderRepository;
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.attachmentRepository = attachmentRepository;
        this.userAccountRepository = userAccountRepository;
        this.accessPolicy = accessPolicy;
        this.filePolicy = filePolicy;
        this.markdownPolicy = markdownPolicy;
        this.storageService = storageService;
        this.auditLogService = auditLogService;
        this.requestIdAccessor = requestIdAccessor;
        this.clock = clock;
        this.documentShares = documentShares;
    }

    /** The authenticated caller with their namespace memberships and platform roles. */
    public record Caller(String userId, Map<Long, NamespaceRole> namespaceRoles, Set<String> platformRoles) {
        public Caller {
            namespaceRoles = namespaceRoles == null ? Map.of() : namespaceRoles;
            platformRoles = platformRoles == null ? Set.of() : platformRoles;
        }

        /** Builds the caller for an authenticated principal, applying {@link #knowledgePlatformRoles}. */
        public static Caller of(String userId, Map<Long, NamespaceRole> namespaceRoles, PlatformPrincipal principal) {
            return new Caller(userId, namespaceRoles,
                    knowledgePlatformRoles(principal, principal != null ? principal.platformRoles() : null));
        }

        NamespaceRole roleIn(Namespace namespace) {
            return namespaceRoles.get(namespace.getId());
        }
    }

    /**
     * Platform roles that count toward knowledge access. API tokens act with team membership only,
     * so a platform role such as SUPER_ADMIN never widens what a token can read; administrators
     * who need every team's knowledge use the web session.
     */
    public static Set<String> knowledgePlatformRoles(Object principal, Set<String> platformRoles) {
        if (platformRoles == null
                || principal instanceof PlatformPrincipal platformPrincipal && "api_token".equals(platformPrincipal.oauthProvider())) {
            return Set.of();
        }
        return platformRoles;
    }

    /** An uploaded file as seen by the service; its content is opened twice (hash, then store). */
    public record Upload(String filename, long sizeBytes, ContentSource content) {
    }

    public record MarkdownUpload(String sourcePath, List<Upload> images, List<String> imagePaths) {
        public MarkdownUpload {
            images = images == null ? List.of() : List.copyOf(images);
            imagePaths = imagePaths == null ? List.of() : List.copyOf(imagePaths);
        }
    }

    @FunctionalInterface
    public interface ContentSource {
        InputStream open() throws IOException;
    }

    /** File bytes ready to stream back to the caller. */
    public record FileContent(String filename,
                              String contentType,
                              long sizeBytes,
                              KnowledgePreviewKind previewKind,
                              ContentSource content) {
    }

    /** Metadata-only filters for listing files. */
    public record DocumentFilter(Long folderId,
                                 boolean recursive,
                                 String keyword,
                                 List<String> extensions,
                                 String ownerId,
                                 Instant updatedFrom,
                                 Instant updatedTo,
                                 String sort,
                                 int page,
                                 int size) {
    }

    private record BaseContext(Namespace namespace, KnowledgeBase base, NamespaceRole role) {
    }

    private record DocumentContext(BaseContext baseContext, KnowledgeDocument document) {
    }

    // ---------------------------------------------------------------- knowledge bases

    @Transactional(readOnly = true)
    public List<KnowledgeBaseResponse> listBases(Caller caller) {
        List<BaseContext> contexts = visibleBases(caller);
        if (contexts.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgeBaseStats> stats = statsFor(contexts.stream().map(context -> context.base().getId()).toList());
        return contexts.stream()
                .map(context -> toBaseResponse(context, stats.get(context.base().getId()), caller))
                .sorted(Comparator.comparing(KnowledgeBaseResponse::namespaceDisplayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(KnowledgeBaseResponse::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public KnowledgeBaseResponse getBase(String namespaceSlug, String baseSlug, Caller caller) {
        BaseContext context = resolveBase(namespaceSlug, baseSlug, caller);
        return toBaseResponse(context, statsFor(List.of(context.base().getId())).get(context.base().getId()), caller);
    }

    @Transactional
    public KnowledgeBaseResponse createBase(CreateKnowledgeBaseRequest request, Caller caller, AuditRequestContext audit) {
        Namespace namespace = findNamespace(request.namespace());
        NamespaceRole role = caller.roleIn(namespace);
        if (!accessPolicy.canRead(namespace, role, caller.platformRoles())) {
            throw new DomainNotFoundException("error.namespace.slug.notFound", request.namespace());
        }
        if (!accessPolicy.canCreateBase(namespace, role, caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        String displayName = normalizeDisplayName(request.displayName());
        String slug = resolveNewBaseSlug(namespace.getId(), request.slug(), displayName);
        KnowledgeBase base = baseRepository.save(new KnowledgeBase(
                namespace.getId(), slug, displayName, filePolicy.normalizeDescription(request.description()), caller.userId()));
        recordAudit(caller, "KNOWLEDGE_BASE_CREATE", TARGET_BASE, base.getId(), audit,
                AuditDetail.builder().put("namespace", namespace.getSlug()).put("slug", slug).build());
        return toBaseResponse(new BaseContext(namespace, base, role), null, caller);
    }

    @Transactional
    public KnowledgeBaseResponse updateBase(String namespaceSlug,
                                            String baseSlug,
                                            UpdateKnowledgeBaseRequest request,
                                            Caller caller,
                                            AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        if (!accessPolicy.canManageBase(context.namespace(), context.base(), context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        context.base().rename(normalizeDisplayName(request.displayName()),
                filePolicy.normalizeDescription(request.description()), caller.userId());
        KnowledgeBase saved = baseRepository.save(context.base());
        recordAudit(caller, "KNOWLEDGE_BASE_UPDATE", TARGET_BASE, saved.getId(), audit, null);
        return toBaseResponse(new BaseContext(context.namespace(), saved, context.role()),
                statsFor(List.of(saved.getId())).get(saved.getId()), caller);
    }

    @Transactional(readOnly = true)
    public KnowledgeShareSettingsResponse getShareSettings(String namespace, String base, Caller caller) {
        BaseContext context = resolveBase(namespace, base, caller);
        requireShareManager(context, caller);
        return baseShareSettings(context.base());
    }

    @Transactional
    public KnowledgeShareSettingsResponse updateShareSettings(String namespace, String base, UpdateKnowledgeShareRequest request,
                                                               Caller caller, AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespace, base, caller);
        requireShareManager(context, caller);
        Instant now = clock.instant();
        Instant expiresAt = VisitorShareExpiration.resolve(request.enabled(), request.expiration(), context.base().getShareExpiresAt(), now);
        for (var setting : request.folders()) {
            KnowledgeFolder folder = findFolderInBase(context, setting.folderId());
            folder.setShareVisibility(setting.visibility());
            recordAudit(caller, "KNOWLEDGE_FOLDER_SHARING", TARGET_FOLDER, folder.getId(), audit,
                    AuditDetail.builder().put("visibility", setting.visibility().name()).build());
        }
        if (request.shareRootFiles() != null) {
            context.base().setShareRootFiles(request.shareRootFiles());
        }
        context.base().configureSharing(request.enabled(), expiresAt, now, caller.userId());
        recordAudit(caller, "KNOWLEDGE_BASE_SHARING", TARGET_BASE, context.base().getId(), audit,
                AuditDetail.builder().put("enabled", request.enabled())
                        .put("shareRootFiles", context.base().isShareRootFiles())
                        .put("expiresAt", expiresAt == null ? null : expiresAt.toString()).build());
        return baseShareSettings(context.base());
    }

    @Transactional(readOnly = true)
    public KnowledgeShareSettingsResponse getDocumentShareSettings(Long documentId, Caller caller) {
        requireShareManager(resolveDocument(documentId, caller).baseContext(), caller);
        return documentShareSettings(documentShares.findById(documentId).orElse(null));
    }

    @Transactional
    public KnowledgeShareSettingsResponse updateDocumentShareSettings(Long documentId, UpdateKnowledgeDocumentShareRequest request,
                                                                       Caller caller, AuditRequestContext audit) {
        documentRepository.findByIdForUpdate(documentId);
        requireShareManager(resolveDocument(documentId, caller).baseContext(), caller);
        var existing = documentShares.findById(documentId);
        Instant now = clock.instant();
        Instant expiration = VisitorShareExpiration.resolve(request.enabled(), request.expiration(),
                existing.map(KnowledgeDocumentShare::getExpiresAt).orElse(null), now);
        KnowledgeDocumentShare saved = null;
        if (request.enabled()) {
            var share = existing.orElseGet(() -> new KnowledgeDocumentShare(documentId));
            share.updateExpiration(expiration, now);
            saved = documentShares.save(share);
        } else {
            existing.ifPresent(documentShares::delete);
        }
        recordAudit(caller, "KNOWLEDGE_DOCUMENT_SHARING", TARGET_DOCUMENT, documentId, audit,
                AuditDetail.builder().put("enabled", request.enabled())
                        .put("expiresAt", expiration == null ? null : expiration.toString()).build());
        return documentShareSettings(saved);
    }

    private static KnowledgeShareSettingsResponse baseShareSettings(KnowledgeBase base) {
        return KnowledgeShareSettingsResponse.forBase(base.getShareId(), base.getShareExpiresAt(), base.isShareRootFiles());
    }

    private static KnowledgeShareSettingsResponse documentShareSettings(KnowledgeDocumentShare share) {
        return share == null
                ? new KnowledgeShareSettingsResponse(null, null, null)
                : new KnowledgeShareSettingsResponse(KnowledgeDocumentShare.URL_PREFIX + share.getShareId(), share.getExpiresAt(), null);
    }

    private void requireShareManager(BaseContext context, Caller caller) {
        if (context.namespace().getType() != NamespaceType.TEAM
                || !accessPolicy.canManageBase(context.namespace(), context.base(), context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
    }

    /** Archive an empty base, retaining its folders and historical bytes. */
    @Transactional
    public void archiveBase(String namespaceSlug, String baseSlug, Caller caller, AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        if (!accessPolicy.canManageBase(context.namespace(), context.base(), context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        if (documentRepository.statsByKnowledgeBaseIds(List.of(context.base().getId())).stream()
                .anyMatch(stats -> stats.documentCount() > 0)) {
            throw new DomainConflictException("error.knowledge.base.notEmpty");
        }
        context.base().archive(caller.userId());
        baseRepository.save(context.base());
        recordAudit(caller, "KNOWLEDGE_BASE_ARCHIVE", TARGET_BASE, context.base().getId(), audit, null);
    }

    // ---------------------------------------------------------------- folders

    @Transactional(readOnly = true)
    public List<KnowledgeFolderResponse> listFolders(String namespaceSlug, String baseSlug, Caller caller) {
        BaseContext context = resolveBase(namespaceSlug, baseSlug, caller);
        Map<Long, Long> counts = documentRepository.countActiveByFolder(context.base().getId());
        boolean canEdit = memberPolicy.canEdit(context.namespace().getId(), caller.userId(), caller.platformRoles());
        return folderRepository.findByKnowledgeBaseId(context.base().getId()).stream()
                .sorted(Comparator.comparing(KnowledgeFolder::getName, String.CASE_INSENSITIVE_ORDER))
                .map(folder -> toFolderResponse(context, folder, counts.getOrDefault(folder.getId(), 0L), caller, canEdit))
                .toList();
    }

    @Transactional
    public KnowledgeFolderResponse createFolder(String namespaceSlug,
                                                String baseSlug,
                                                CreateKnowledgeFolderRequest request,
                                                Caller caller,
                                                AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        requireContribute(context, caller);
        List<KnowledgeFolder> folders = folderRepository.findByKnowledgeBaseId(context.base().getId());
        requireFolderInBase(new KnowledgeFolderTree(folders), request.parentId());
        String name = filePolicy.normalizeFolderName(request.name());
        requireUniqueSiblingName(folders, request.parentId(), name, null);
        KnowledgeFolder folder = folderRepository.save(
                new KnowledgeFolder(context.base().getId(), request.parentId(), name, caller.userId()));
        recordAudit(caller, "KNOWLEDGE_FOLDER_CREATE", TARGET_FOLDER, folder.getId(), audit,
                AuditDetail.builder().put("knowledgeBaseId", context.base().getId()).put("name", name).build());
        return toFolderResponse(context, folder, 0L, caller);
    }

    @Transactional
    public KnowledgeFolderResponse updateFolder(String namespaceSlug,
                                                String baseSlug,
                                                Long folderId,
                                                UpdateKnowledgeFolderRequest request,
                                                Caller caller,
                                                AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        KnowledgeFolder folder = findFolderInBase(context, folderId);
        if (!memberPolicy.canEdit(context.namespace().getId(), caller.userId(), caller.platformRoles()) || !accessPolicy.canManageFolder(context.namespace(), context.base(), folder, caller.userId(),
                context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        List<KnowledgeFolder> folders = folderRepository.findByKnowledgeBaseId(context.base().getId());
        KnowledgeFolderTree tree = new KnowledgeFolderTree(folders);
        requireFolderInBase(tree, request.parentId());
        tree.assertCanMove(folder.getId(), request.parentId());
        String name = filePolicy.normalizeFolderName(request.name());
        requireUniqueSiblingName(folders, request.parentId(), name, folder.getId());
        folder.rename(name);
        folder.moveTo(request.parentId());
        KnowledgeFolder saved = folderRepository.save(folder);
        recordAudit(caller, "KNOWLEDGE_FOLDER_UPDATE", TARGET_FOLDER, saved.getId(), audit,
                AuditDetail.builder().put("name", name).put("parentId", request.parentId()).build());
        long count = documentRepository.countActiveByFolder(context.base().getId()).getOrDefault(saved.getId(), 0L);
        return toFolderResponse(context, saved, count, caller);
    }

    @Transactional
    public void deleteFolder(String namespaceSlug,
                             String baseSlug,
                             Long folderId,
                             Caller caller,
                             AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        KnowledgeFolder folder = findFolderInBase(context, folderId);
        if (!memberPolicy.canEdit(context.namespace().getId(), caller.userId(), caller.platformRoles()) || !accessPolicy.canManageFolder(context.namespace(), context.base(), folder, caller.userId(),
                context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        if (folderRepository.existsByParentId(folder.getId()) || documentRepository.existsActiveInFolder(folder.getId())) {
            throw new DomainConflictException("error.knowledge.folder.notEmpty");
        }
        folderRepository.delete(folder);
        recordAudit(caller, "KNOWLEDGE_FOLDER_DELETE", TARGET_FOLDER, folder.getId(), audit,
                AuditDetail.builder().put("name", folder.getName()).build());
    }

    // ---------------------------------------------------------------- documents

    @Transactional(readOnly = true)
    public PageResponse<KnowledgeDocumentResponse> listDocuments(String namespaceSlug,
                                                                 String baseSlug,
                                                                 DocumentFilter filter,
                                                                 Caller caller) {
        BaseContext context = resolveBase(namespaceSlug, baseSlug, caller);
        Collection<Long> folderIds = null;
        if (filter.folderId() != null) {
            KnowledgeFolderTree tree = new KnowledgeFolderTree(folderRepository.findByKnowledgeBaseId(context.base().getId()));
            requireFolderInBase(tree, filter.folderId());
            folderIds = filter.recursive() ? tree.subtreeIds(filter.folderId()) : List.of(filter.folderId());
        }
        List<String> extensions = filter.extensions() == null ? List.of() : filter.extensions().stream()
                .filter(Objects::nonNull)
                .map(value -> value.strip().toLowerCase(Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        KnowledgeDocumentSearch search = new KnowledgeDocumentSearch(
                List.of(context.base().getId()), folderIds, !filter.recursive() && filter.folderId() == null,
                filter.keyword(), extensions, filter.ownerId(),
                filter.updatedFrom(), filter.updatedTo());
        int size = Math.min(Math.max(filter.size(), 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(filter.page(), 0), size, sortFor(filter.sort()));
        Page<KnowledgeDocument> page = documentRepository.search(search, pageable);
        List<KnowledgeDocumentResponse> items = toDocumentResponses(
                Map.of(context.base().getId(), context), page.getContent(), caller);
        return new PageResponse<>(items, page.getTotalElements(), page.getNumber(), page.getSize());
    }

    /** Lists original files in stable ID order without fetching file bytes or counting all matches. */
    @Transactional(readOnly = true)
    public KnowledgeDownloadManifest downloadManifest(String namespaceSlug, String baseSlug, Long folderId,
                                                       long afterId, int size, Caller caller) {
        BaseContext context = resolveBase(namespaceSlug, baseSlug, caller);
        memberPolicy.assertDownload(context.namespace().getId(), caller.userId(), caller.platformRoles());
        Long baseId = context.base().getId();
        List<KnowledgeFolder> folders = folderRepository.findByKnowledgeBaseId(baseId);
        Collection<Long> folderIds = null;
        if (folderId != null) {
            KnowledgeFolderTree tree = new KnowledgeFolderTree(folders);
            requireFolderInBase(tree, folderId);
            folderIds = tree.subtreeIds(folderId);
        }
        int limit = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        List<KnowledgeDocument> candidates = documentRepository.findPublishedAfter(
                baseId, folderIds, Math.max(afterId, 0), limit + 1);
        List<KnowledgeDocument> documents = candidates.stream().limit(limit).toList();
        Map<Long, KnowledgeFolder> foldersById = folders.stream()
                .collect(Collectors.toMap(KnowledgeFolder::getId, Function.identity()));
        Map<Long, KnowledgeDocumentVersion> versions = publishedVersions(documents);
        List<KnowledgeDownloadManifest.Entry> items = new ArrayList<>();
        for (KnowledgeDocument document : documents) {
            KnowledgeDocumentVersion version = versions.get(document.getPublishedVersionId());
            if (version == null || version.getStatus() != KnowledgeDocumentVersionStatus.PUBLISHED) {
                continue;
            }
            List<String> path = folderPath(foldersById, document.getFolderId()).stream()
                    .dropWhile(folder -> folderId != null && !folderId.equals(folder.id()))
                    .filter(folder -> !Objects.equals(folderId, folder.id()))
                    .map(KnowledgeFolderPathItem::name)
                    .toList();
            String url = "/api/v1/knowledge/documents/" + document.getId() + "/content?version=" + version.getVersionNumber();
            String fileName = version.getSourceFilename();
            if (fileName == null || fileName.isBlank()) {
                fileName = document.getTitle();
            }
            items.add(new KnowledgeDownloadManifest.Entry(document.getId(), version.getVersionNumber(),
                    fileName, path, version.getSizeBytes(), url));
        }
        return new KnowledgeDownloadManifest(items, candidates.size() > limit ? documents.getLast().getId() : null);
    }

    /**
     * Searches title, description, summary and extracted text across every knowledge base the
     * caller can read, optionally narrowed by team space and membership.
     */
    @Transactional(readOnly = true)
    public PageResponse<KnowledgeDocumentSearchHitResponse> searchDocuments(String keyword,
                                                                           String namespaceSlug,
                                                                           boolean memberOnly,
                                                                           int page,
                                                                           int size,
                                                                           Caller caller) {
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int pageNumber = Math.max(page, 0);
        String normalizedKeyword = keyword == null ? "" : keyword.strip();
        if (normalizedKeyword.length() > MAX_SEARCH_KEYWORD_LENGTH) {
            normalizedKeyword = normalizedKeyword.substring(0, MAX_SEARCH_KEYWORD_LENGTH);
        }
        String namespaceFilter = namespaceSlug == null || namespaceSlug.isBlank()
                ? null
                : namespaceSlug.strip().replaceFirst("^@", "");
        Map<Long, BaseContext> contexts = visibleBases(caller).stream()
                .filter(context -> namespaceFilter == null || context.namespace().getSlug().equals(namespaceFilter))
                .filter(context -> !memberOnly || (context.namespace().getType() == NamespaceType.TEAM && context.role() != null))
                .collect(Collectors.toMap(context -> context.base().getId(), Function.identity()));
        if (normalizedKeyword.isEmpty() || contexts.isEmpty()) {
            return new PageResponse<>(List.of(), 0, pageNumber, pageSize);
        }
        Page<KnowledgeContentSearchRepository.Hit> result = textService.search(
                contexts.keySet(), normalizedKeyword, PageRequest.of(pageNumber, pageSize));
        Map<Long, KnowledgeDocument> found = documentRepository.findByIdIn(
                result.getContent().stream().map(KnowledgeContentSearchRepository.Hit::documentId).toList()).stream()
                .collect(Collectors.toMap(KnowledgeDocument::getId, Function.identity()));
        List<KnowledgeDocument> documents = result.getContent().stream()
                .map(hit -> found.get(hit.documentId())).filter(Objects::nonNull).toList();
        Map<Long, String> snippets = new java.util.HashMap<>();
        result.getContent().forEach(hit -> snippets.put(hit.documentId(), hit.snippet()));
        Map<Long, KnowledgeDocumentSummary> summaries = textService.summaries(documents.stream()
                .map(KnowledgeDocument::getPublishedVersionId).filter(Objects::nonNull).toList());
        List<KnowledgeDocumentSearchHitResponse> items = toDocumentResponses(contexts, documents, caller).stream()
                .map(document -> {
                    BaseContext context = contexts.get(document.knowledgeBaseId());
                    KnowledgeDocumentSummary summary = summaries.get(found.get(document.id()).getPublishedVersionId());
                    return new KnowledgeDocumentSearchHitResponse(document,
                            context.namespace().getSlug(), context.namespace().getDisplayName(),
                            context.base().getSlug(), context.base().getDisplayName(),
                            summary == null ? null : summary.getSummary(), snippets.get(document.id()));
                })
                .toList();
        return new PageResponse<>(items, result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @Transactional
    public KnowledgeDocumentResponse uploadDocument(String namespaceSlug,
                                                    String baseSlug,
                                                    Upload upload,
                                                    Long folderId,
                                                    String title,
                                                    String description,
                                                    Caller caller,
                                                    AuditRequestContext audit) {
        return uploadDocument(namespaceSlug, baseSlug, upload, new MarkdownUpload(null, null, null),
                folderId, title, description, caller, audit);
    }

    @Transactional
    public KnowledgeDocumentResponse uploadDocument(String namespaceSlug, String baseSlug, Upload upload,
                                                    MarkdownUpload markdown, Long folderId, String title,
                                                    String description, Caller caller, AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        requireContribute(context, caller);
        String extension = filePolicy.validateUpload(upload.filename(), upload.sizeBytes());
        String filename = filePolicy.validateFilename(upload.filename());
        baseRepository.findByIdForUpdate(context.base().getId());
        if (documentRepository.existsActiveFilename(context.base().getId(), folderId, filename)) {
            throw new DomainConflictException("error.knowledge.document.nameExists", filename);
        }
        String sourcePath = validateMarkdownUpload(upload, markdown);
        requireFolderInBase(new KnowledgeFolderTree(folderRepository.findByKnowledgeBaseId(context.base().getId())), folderId);
        storageQuotaGuard.assertCanStore(caller.userId(), incomingBytes(upload, markdown));

        KnowledgeDocument document = documentRepository.save(new KnowledgeDocument(
                context.base().getId(),
                folderId,
                newDocumentSlug(context.base().getId()),
                filePolicy.normalizeTitle(title, filename),
                filePolicy.normalizeDescription(description),
                caller.userId()));
        KnowledgeDocumentVersion version = storeVersion(context.base(), document, 1, upload, filename, extension, null, caller);
        version.setSourcePath(sourcePath);
        storeImages(version, markdown);
        document.publish(version, extension);
        KnowledgeDocument saved = documentRepository.save(document);
        textService.versionPublished(saved.getId(), version.getId());
        recordAudit(caller, "KNOWLEDGE_DOCUMENT_UPLOAD", TARGET_DOCUMENT, saved.getId(), audit,
                AuditDetail.builder()
                        .put("knowledgeBaseId", context.base().getId())
                        .put("fileName", filename)
                        .put("sizeBytes", upload.sizeBytes())
                        .put("sha256", version.getSha256())
                        .build());
        return toDocumentResponse(context, saved, version, userNames(List.of(saved.getOwnerId())), caller);
    }

    @Transactional(readOnly = true)
    public KnowledgeDocumentDetailResponse getDocument(Long documentId, Caller caller) {
        DocumentContext context = resolveDocument(documentId, caller);
        KnowledgeDocument document = context.document();
        KnowledgeDocumentVersion version = currentVersion(document);
        KnowledgeDocumentResponse response = toDocumentResponse(
                context.baseContext(), document, version, userNames(List.of(document.getOwnerId())), caller);
        KnowledgeBase base = context.baseContext().base();
        KnowledgeBaseResponse baseResponse = toBaseResponse(context.baseContext(),
                statsFor(List.of(base.getId())).get(base.getId()), caller);
        Optional<KnowledgeDocumentSummary> summary = textService.summary(version.getId());
        return new KnowledgeDocumentDetailResponse(response, baseResponse, folderPath(base.getId(), document.getFolderId()),
                version.getSha256(), textService.text(version.getId()).map(KnowledgeDocumentText::getStatus).orElse(null),
                summary.map(KnowledgeDocumentSummary::getSummary).orElse(null),
                summary.map(KnowledgeDocumentSummary::getKeywords).orElse(List.of()));
    }

    @Transactional
    public KnowledgeDocumentResponse updateDocument(Long documentId,
                                                    UpdateKnowledgeDocumentRequest request,
                                                    Caller caller,
                                                    AuditRequestContext audit) {
        DocumentContext context = resolveDocument(documentId, caller);
        requireManageDocument(context, caller);
        KnowledgeDocument document = context.document();
        requireFolderInBase(new KnowledgeFolderTree(folderRepository.findByKnowledgeBaseId(document.getKnowledgeBaseId())),
                request.folderId());
        document.updateDetails(filePolicy.normalizeTitle(request.title(), null),
                filePolicy.normalizeDescription(request.description()), request.folderId());
        KnowledgeDocument saved = documentRepository.save(document);
        recordAudit(caller, "KNOWLEDGE_DOCUMENT_UPDATE", TARGET_DOCUMENT, saved.getId(), audit,
                AuditDetail.builder().put("title", saved.getTitle()).put("folderId", saved.getFolderId()).build());
        return toDocumentResponse(context.baseContext(), saved, currentVersion(saved),
                userNames(List.of(saved.getOwnerId())), caller);
    }

    /** Deleting archives the file and hides it from every listing; stored objects are kept. */
    @Transactional
    public void deleteDocument(Long documentId, Caller caller, AuditRequestContext audit) {
        DocumentContext context = resolveDocument(documentId, caller);
        requireManageDocument(context, caller);
        archiveDocument(context.document(), caller, audit);
    }

    /** Validates the entire selection before archiving files in the same transaction. */
    @Transactional
    public void batchDeleteDocuments(String namespaceSlug, String baseSlug, List<Long> documentIds,
                                     Caller caller, AuditRequestContext audit) {
        BaseContext context = resolveWritableBase(namespaceSlug, baseSlug, caller);
        if (!accessPolicy.canManageBase(context.namespace(), context.base(), context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        memberPolicy.assertEdit(context.namespace().getId(), caller.userId(), caller.platformRoles());

        List<KnowledgeDocument> documents = documentIds.stream().distinct().sorted()
                .map(id -> documentRepository.findByIdForUpdate(id)
                        .filter(document -> context.base().getId().equals(document.getKnowledgeBaseId()))
                        .filter(document -> document.isActive() && !document.isHidden())
                        .orElseThrow(() -> new DomainNotFoundException("error.knowledge.document.notFound", id)))
                .toList();
        documents.forEach(document -> archiveDocument(document, caller, audit));
    }

    private void archiveDocument(KnowledgeDocument document, Caller caller, AuditRequestContext audit) {
        document.archive();
        documentRepository.save(document);
        recordAudit(caller, "KNOWLEDGE_DOCUMENT_DELETE", TARGET_DOCUMENT, document.getId(), audit,
                AuditDetail.builder().put("title", document.getTitle()).build());
    }

    // ---------------------------------------------------------------- versions

    @Transactional(readOnly = true)
    public List<KnowledgeDocumentVersionResponse> listVersions(Long documentId, Caller caller) {
        DocumentContext context = resolveDocument(documentId, caller);
        List<KnowledgeDocumentVersion> versions = publishedVersions(context.document());
        Map<String, String> names = userNames(versions.stream().map(KnowledgeDocumentVersion::getCreatedBy).toList());
        Long currentId = context.document().getPublishedVersionId();
        return versions.stream().map(version -> toVersionResponse(version, names, currentId)).toList();
    }

    @Transactional
    public KnowledgeDocumentVersionResponse uploadVersion(Long documentId,
                                                          Upload upload,
                                                          String changeNote,
                                                          Caller caller,
                                                          AuditRequestContext audit) {
        return uploadVersion(documentId, upload, new MarkdownUpload(null, null, null), changeNote, caller, audit);
    }

    @Transactional
    public KnowledgeDocumentVersionResponse uploadVersion(Long documentId, Upload upload, MarkdownUpload markdown,
                                                          String changeNote, Caller caller, AuditRequestContext audit) {
        documentRepository.findByIdForUpdate(documentId);
        DocumentContext context = resolveDocument(documentId, caller);
        if (!accessPolicy.canContribute(context.baseContext().namespace(), context.baseContext().base(),
                context.baseContext().role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
        String extension = filePolicy.validateUpload(upload.filename(), upload.sizeBytes());
        String filename = filePolicy.validateFilename(upload.filename());
        KnowledgeDocument document = context.document();
        KnowledgeDocumentVersion previous = currentVersion(document);
        if (markdown.sourcePath() == null && previous.getSourcePath() != null) {
            String previousPath = previous.getSourcePath();
            markdown = new MarkdownUpload(previousPath.substring(0, previousPath.lastIndexOf('/') + 1) + filename,
                    markdown.images(), markdown.imagePaths());
        }
        String sourcePath = validateMarkdownUpload(upload, markdown);
        if (filePolicy.supportsImageAttachments(extension)) {
            var combined = new ArrayList<KnowledgeMarkdownPolicy.Image>();
            var replaced = Set.copyOf(markdown.imagePaths());
            attachmentRepository.findByDocumentVersionId(previous.getId()).stream()
                    .filter(image -> !replaced.contains(image.getRelativePath()))
                    .forEach(image -> combined.add(new KnowledgeMarkdownPolicy.Image(image.getRelativePath(), image.getFileName(), image.getSizeBytes())));
            for (int i = 0; i < markdown.images().size(); i++) {
                Upload image = markdown.images().get(i);
                combined.add(new KnowledgeMarkdownPolicy.Image(markdown.imagePaths().get(i), image.filename(), image.sizeBytes()));
            }
            markdownPolicy.validate(filename, upload.sizeBytes(), sourcePath, combined);
        }
        // Images carried forward from the previous version reuse their stored objects; only new bytes count.
        storageQuotaGuard.assertCanStore(caller.userId(), incomingBytes(upload, markdown));
        KnowledgeDocumentVersion version = storeVersion(context.baseContext().base(), document, nextVersionNumber(document),
                upload, filename, extension, filePolicy.normalizeChangeNote(changeNote), caller);
        version.setSourcePath(sourcePath);
        if (filePolicy.supportsImageAttachments(extension)) {
            copyImages(previous, version, Set.copyOf(markdown.imagePaths()));
        }
        storeImages(version, markdown);
        document.publish(version, extension);
        documentRepository.save(document);
        textService.versionPublished(document.getId(), version.getId());
        recordAudit(caller, "KNOWLEDGE_DOCUMENT_VERSION_UPLOAD", TARGET_DOCUMENT, document.getId(), audit,
                AuditDetail.builder()
                        .put("version", version.getVersionNumber())
                        .put("fileName", filename)
                        .put("sizeBytes", upload.sizeBytes())
                        .put("sha256", version.getSha256())
                        .build());
        return toVersionResponse(version, userNames(List.of(caller.userId())), version.getId());
    }

    /** Restoring copies an earlier version forward as a new current version, keeping history linear. */
    @Transactional
    public KnowledgeDocumentVersionResponse restoreVersion(Long documentId,
                                                           int versionNumber,
                                                           String changeNote,
                                                           Caller caller,
                                                           AuditRequestContext audit) {
        DocumentContext context = resolveDocument(documentId, caller);
        requireManageDocument(context, caller);
        KnowledgeDocument document = context.document();
        KnowledgeDocumentVersion source = findPublishedVersion(document, versionNumber);
        KnowledgeDocumentVersion restored = new KnowledgeDocumentVersion(
                document.getId(),
                nextVersionNumber(document),
                source.getContentObjectKey(),
                source.getContentType(),
                source.getSourceFilename(),
                source.getSizeBytes(),
                source.getSha256(),
                filePolicy.normalizeChangeNote(changeNote),
                caller.userId());
        restored.publishDirectly(caller.userId());
        restored = versionRepository.save(restored);
        restored.setSourcePath(source.getSourcePath());
        copyImages(source, restored, Set.of());
        document.publish(restored, filePolicy.extensionOf(source.getSourceFilename()));
        documentRepository.save(document);
        textService.versionPublished(document.getId(), restored.getId());
        recordAudit(caller, "KNOWLEDGE_DOCUMENT_VERSION_RESTORE", TARGET_DOCUMENT, document.getId(), audit,
                AuditDetail.builder()
                        .put("restoredFrom", versionNumber)
                        .put("version", restored.getVersionNumber())
                        .build());
        return toVersionResponse(restored, userNames(List.of(caller.userId())), restored.getId());
    }

    @Transactional
    public FileContent openContent(Long documentId, Integer versionNumber, Caller caller) {
        return openContent(documentId, versionNumber, caller, false, null);
    }

    /**
     * Opens a file version for download or inline preview. Every granted read is audited with
     * the version, the mode and whether a web session or an API token made it.
     */
    @Transactional
    public FileContent openContent(Long documentId, Integer versionNumber, Caller caller, boolean inline,
                                   AuditRequestContext audit) {
        DocumentContext context = resolveDocument(documentId, caller);
        KnowledgeDocument document = context.document();
        KnowledgeDocumentVersion version = versionNumber == null
                ? currentVersion(document)
                : findPublishedVersion(document, versionNumber);
        String filename = version.getSourceFilename() != null && !version.getSourceFilename().isBlank()
                ? version.getSourceFilename()
                : document.getTitle();
        // Previews stream the original file to the browser, so they are bound to the download capability.
        memberPolicy.assertDownload(context.baseContext().namespace().getId(), caller.userId(), caller.platformRoles());
        Long apiTokenId = audit != null ? audit.apiTokenId() : null;
        recordAudit(caller, inline ? "KNOWLEDGE_DOCUMENT_PREVIEW" : "KNOWLEDGE_DOCUMENT_DOWNLOAD",
                TARGET_DOCUMENT, document.getId(), audit,
                AuditDetail.builder()
                        .put("version", version.getVersionNumber())
                        .put("fileName", filename)
                        .put("sizeBytes", version.getSizeBytes())
                        .put("authMethod", apiTokenId != null ? "api_token" : "session")
                        .put("apiTokenId", apiTokenId)
                        .build());
        return fileContent(filename, version);
    }

    FileContent fileContent(String filename, KnowledgeDocumentVersion version) {
        String objectKey = version.getContentObjectKey();
        return new FileContent(filename, version.getContentType(), version.getSizeBytes(),
                filePolicy.previewKindFor(filePolicy.extensionOf(filename)), () -> storageService.getObject(objectKey));
    }

    /**
     * Returns the agent-readable Markdown of a file version. The text is derived from the file, so
     * it requires the same download capability and every read is audited like a download.
     */
    @Transactional
    public KnowledgeDocumentTextResponse openText(Long documentId, Integer versionNumber, Caller caller,
                                                  AuditRequestContext audit) {
        DocumentContext context = resolveDocument(documentId, caller);
        KnowledgeDocument document = context.document();
        KnowledgeDocumentVersion version = versionNumber == null
                ? currentVersion(document)
                : findPublishedVersion(document, versionNumber);
        memberPolicy.assertDownload(context.baseContext().namespace().getId(), caller.userId(), caller.platformRoles());
        Optional<KnowledgeDocumentText> text = textService.text(version.getId());
        boolean completed = text.map(KnowledgeDocumentText::isCompleted).orElse(false);
        if (completed) {
            Long apiTokenId = audit != null ? audit.apiTokenId() : null;
            recordAudit(caller, "KNOWLEDGE_DOCUMENT_TEXT_READ", TARGET_DOCUMENT, document.getId(), audit,
                    AuditDetail.builder()
                            .put("version", version.getVersionNumber())
                            .put("charCount", text.get().getCharCount())
                            .put("authMethod", apiTokenId != null ? "api_token" : "session")
                            .put("apiTokenId", apiTokenId)
                            .build());
        }
        Optional<KnowledgeDocumentSummary> summary = textService.summary(version.getId());
        return new KnowledgeDocumentTextResponse(document.getId(), version.getVersionNumber(), document.getTitle(),
                version.getSourceFilename(), text.map(KnowledgeDocumentText::getStatus).orElse(null),
                text.map(KnowledgeDocumentText::getExtractor).orElse(null),
                text.map(KnowledgeDocumentText::getCharCount).orElse(null),
                text.map(KnowledgeDocumentText::isTruncated).orElse(false),
                text.map(KnowledgeDocumentText::getExtractedAt).orElse(null),
                summary.map(KnowledgeDocumentSummary::getSummary).orElse(null),
                summary.map(KnowledgeDocumentSummary::getKeywords).orElse(List.of()),
                completed ? text.get().getContent() : null);
    }

    @Transactional(readOnly = true)
    public KnowledgeMarkdownImagesResponse listImages(Long documentId, Integer versionNumber, Caller caller) {
        DocumentContext context = resolveDocument(documentId, caller);
        memberPolicy.assertDownload(context.baseContext().namespace().getId(), caller.userId(), caller.platformRoles());
        KnowledgeDocument document = context.document();
        KnowledgeDocumentVersion version = versionNumber == null ? currentVersion(document) : findPublishedVersion(document, versionNumber);
        return versionImages(version);
    }

    KnowledgeMarkdownImagesResponse versionImages(KnowledgeDocumentVersion version) {
        return new KnowledgeMarkdownImagesResponse(version.getSourcePath(),
                attachmentRepository.findByDocumentVersionId(version.getId()).stream()
                        .map(image -> new KnowledgeMarkdownImagesResponse.Image(image.getId(), image.getRelativePath())).toList());
    }

    @Transactional(readOnly = true)
    public FileContent openImage(Long documentId, Long imageId, Integer versionNumber, Caller caller) {
        DocumentContext context = resolveDocument(documentId, caller);
        KnowledgeDocument document = context.document();
        // Markdown and MDX images are document content and follow the same download capability.
        memberPolicy.assertDownload(context.baseContext().namespace().getId(), caller.userId(), caller.platformRoles());
        KnowledgeDocumentVersion version = versionNumber == null ? currentVersion(document) : findPublishedVersion(document, versionNumber);
        return versionImage(version, imageId);
    }

    FileContent versionImage(KnowledgeDocumentVersion version, Long imageId) {
        KnowledgeAttachment image = attachmentRepository.findById(imageId)
                .filter(candidate -> candidate.getDocumentVersionId().equals(version.getId()))
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.markdown.imageNotFound"));
        return new FileContent(image.getFileName(), image.getContentType(), image.getSizeBytes(), KnowledgePreviewKind.IMAGE,
                () -> storageService.getObject(image.getObjectKey()));
    }

    private String validateMarkdownUpload(Upload upload, MarkdownUpload markdown) {
        if (markdown.images().size() != markdown.imagePaths().size()) {
            throw new DomainBadRequestException("error.knowledge.markdown.pathInvalid");
        }
        List<KnowledgeMarkdownPolicy.Image> images = new ArrayList<>();
        for (int i = 0; i < markdown.images().size(); i++) {
            Upload image = markdown.images().get(i);
            images.add(new KnowledgeMarkdownPolicy.Image(markdown.imagePaths().get(i), image.filename(), image.sizeBytes()));
        }
        return markdownPolicy.validate(filePolicy.validateFilename(upload.filename()), upload.sizeBytes(), markdown.sourcePath(), images);
    }

    /** Bytes an upload adds to object storage: the file itself plus any newly uploaded Markdown images. */
    private static long incomingBytes(Upload upload, MarkdownUpload markdown) {
        long total = Math.max(0L, upload.sizeBytes());
        for (Upload image : markdown.images()) {
            total += Math.max(0L, image.sizeBytes());
        }
        return total;
    }

    private void storeImages(KnowledgeDocumentVersion version, MarkdownUpload markdown) {
        for (int i = 0; i < markdown.images().size(); i++) {
            Upload image = markdown.images().get(i);
            String versionKey = version.getContentObjectKey();
            String objectKey = versionKey.substring(0, versionKey.lastIndexOf('/') + 1) + "images/" + UUID.randomUUID();
            String contentType = filePolicy.contentTypeFor(filePolicy.extensionOf(image.filename()));
            String sha256 = sha256Of(image);
            deleteOnRollback(objectKey);
            try (InputStream content = image.content().open()) {
                storageService.putObject(objectKey, content, image.sizeBytes(), contentType);
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to store Markdown image", e);
            }
            attachmentRepository.save(new KnowledgeAttachment(version.getId(), markdown.imagePaths().get(i), image.filename(),
                    contentType, image.sizeBytes(), sha256, objectKey));
        }
    }

    private void copyImages(KnowledgeDocumentVersion source, KnowledgeDocumentVersion target, Set<String> replacedPaths) {
        attachmentRepository.findByDocumentVersionId(source.getId()).stream()
                .filter(image -> !replacedPaths.contains(image.getRelativePath()))
                .forEach(image -> attachmentRepository.save(image.copyTo(target.getId())));
    }

    // ---------------------------------------------------------------- resolution

    /**
     * Active knowledge bases the caller can read: all of them for super admins (web sessions only, see
     * {@link #knowledgePlatformRoles}), otherwise those in their namespaces.
     */
    private List<BaseContext> visibleBases(Caller caller) {
        List<KnowledgeBase> bases = caller.platformRoles().contains("SUPER_ADMIN")
                ? baseRepository.findByStatus(KnowledgeBaseStatus.ACTIVE)
                : caller.namespaceRoles().isEmpty()
                        ? List.of()
                        : baseRepository.findByNamespaceIdInAndStatus(caller.namespaceRoles().keySet(), KnowledgeBaseStatus.ACTIVE);
        if (bases.isEmpty()) {
            return List.of();
        }
        Map<Long, Namespace> namespaces = namespaceRepository
                .findByIdIn(bases.stream().map(KnowledgeBase::getNamespaceId).distinct().toList()).stream()
                .collect(Collectors.toMap(Namespace::getId, Function.identity()));
        return bases.stream()
                .filter(base -> namespaces.containsKey(base.getNamespaceId()))
                .map(base -> {
                    Namespace namespace = namespaces.get(base.getNamespaceId());
                    return new BaseContext(namespace, base, caller.roleIn(namespace));
                })
                .filter(context -> accessPolicy.canRead(context.namespace(), context.role(), caller.platformRoles()))
                .filter(context -> com.iflytek.skillhub.auth.token.McpTokenGrants.baseAllowed(context.namespace().getId(), context.base().getId()))
                .toList();
    }

    private BaseContext resolveBase(String namespaceSlug, String baseSlug, Caller caller) {
        return resolveBase(namespaceSlug, baseSlug, caller, false);
    }

    private BaseContext resolveWritableBase(String namespaceSlug, String baseSlug, Caller caller) {
        return resolveBase(namespaceSlug, baseSlug, caller, true);
    }

    private BaseContext resolveBase(String namespaceSlug, String baseSlug, Caller caller, boolean lock) {
        Namespace namespace = findNamespace(namespaceSlug);
        NamespaceRole role = caller.roleIn(namespace);
        if (!accessPolicy.canRead(namespace, role, caller.platformRoles())) {
            throw new DomainNotFoundException("error.knowledge.base.notFound", baseSlug);
        }
        KnowledgeBase base = (lock ? baseRepository.findByNamespaceIdAndSlugForUpdate(namespace.getId(), baseSlug)
                : baseRepository.findByNamespaceIdAndSlug(namespace.getId(), baseSlug))
                .filter(candidate -> candidate.getStatus() == KnowledgeBaseStatus.ACTIVE)
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.base.notFound", baseSlug));
        if (!com.iflytek.skillhub.auth.token.McpTokenGrants.baseAllowed(namespace.getId(), base.getId())) {
            throw new DomainNotFoundException("error.knowledge.base.notFound", baseSlug);
        }
        return new BaseContext(namespace, base, role);
    }

    private DocumentContext resolveDocument(Long documentId, Caller caller) {
        KnowledgeDocument document = documentRepository.findById(documentId)
                .filter(KnowledgeDocument::isActive)
                .filter(candidate -> !candidate.isHidden())
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.document.notFound", documentId));
        KnowledgeBase base = baseRepository.findById(document.getKnowledgeBaseId())
                .filter(candidate -> candidate.getStatus() == KnowledgeBaseStatus.ACTIVE)
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.document.notFound", documentId));
        Namespace namespace = namespaceRepository.findById(base.getNamespaceId())
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.document.notFound", documentId));
        NamespaceRole role = caller.roleIn(namespace);
        if (!com.iflytek.skillhub.auth.token.McpTokenGrants.baseAllowed(namespace.getId(), base.getId())
                || !accessPolicy.canRead(namespace, role, caller.platformRoles())) {
            throw new DomainNotFoundException("error.knowledge.document.notFound", documentId);
        }
        return new DocumentContext(new BaseContext(namespace, base, role), document);
    }

    private Namespace findNamespace(String namespaceSlug) {
        String slug = namespaceSlug != null && namespaceSlug.startsWith("@") ? namespaceSlug.substring(1) : namespaceSlug;
        return namespaceRepository.findBySlug(slug)
                .orElseThrow(() -> new DomainNotFoundException("error.namespace.slug.notFound", namespaceSlug));
    }

    private KnowledgeFolder findFolderInBase(BaseContext context, Long folderId) {
        return folderRepository.findById(folderId)
                .filter(folder -> folder.getKnowledgeBaseId().equals(context.base().getId()))
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.folder.notFound", folderId));
    }

    private void requireFolderInBase(KnowledgeFolderTree tree, Long folderId) {
        if (folderId != null && !tree.contains(folderId)) {
            throw new DomainNotFoundException("error.knowledge.folder.notFound", folderId);
        }
    }

    private void requireUniqueSiblingName(List<KnowledgeFolder> folders, Long parentId, String name, Long excludeId) {
        boolean exists = folders.stream()
                .filter(folder -> !Objects.equals(folder.getId(), excludeId))
                .anyMatch(folder -> Objects.equals(folder.getParentId(), parentId) && folder.getName().equalsIgnoreCase(name));
        if (exists) {
            throw new DomainConflictException("error.knowledge.folder.nameExists", name);
        }
    }

    private void requireContribute(BaseContext context, Caller caller) {
        memberPolicy.assertEdit(context.namespace().getId(), caller.userId(), caller.platformRoles());
        if (!accessPolicy.canContribute(context.namespace(), context.base(), context.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
    }

    private void requireManageDocument(DocumentContext context, Caller caller) {
        memberPolicy.assertEdit(context.baseContext().namespace().getId(), caller.userId(), caller.platformRoles());
        BaseContext base = context.baseContext();
        if (!accessPolicy.canManageDocument(base.namespace(), base.base(), context.document(), caller.userId(),
                base.role(), caller.platformRoles())) {
            throw new DomainForbiddenException("error.knowledge.permission.denied");
        }
    }

    // ---------------------------------------------------------------- versions & storage

    private KnowledgeDocumentVersion storeVersion(KnowledgeBase base,
                                                  KnowledgeDocument document,
                                                  int versionNumber,
                                                  Upload upload,
                                                  String filename,
                                                  String extension,
                                                  String changeNote,
                                                  Caller caller) {
        String objectKey = "knowledge/%d/%d/v%d/%s".formatted(base.getId(), document.getId(), versionNumber, UUID.randomUUID());
        String contentType = filePolicy.contentTypeFor(extension);
        String sha256 = sha256Of(upload);
        deleteOnRollback(objectKey);
        try (InputStream content = upload.content().open()) {
            storageService.putObject(objectKey, content, upload.sizeBytes(), contentType);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store knowledge file", e);
        }
        KnowledgeDocumentVersion version = new KnowledgeDocumentVersion(
                document.getId(), versionNumber, objectKey, contentType, filename, upload.sizeBytes(), sha256,
                changeNote, caller.userId());
        version.publishDirectly(caller.userId());
        return versionRepository.save(version);
    }

    /** A failed bundle must not leave partially uploaded content in object storage. */
    private void deleteOnRollback(String objectKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) return;
                try {
                    storageService.deleteObject(objectKey);
                } catch (RuntimeException error) {
                    org.slf4j.LoggerFactory.getLogger(KnowledgeAppService.class)
                            .warn("Failed to clean up a rolled-back knowledge upload", error);
                }
            }
        });
    }

    /** Hashes the upload in its own pass so the digest never depends on how storage consumes the stream. */
    private static String sha256Of(Upload upload) {
        try (InputStream raw = upload.content().open();
             DigestInputStream digestStream = new DigestInputStream(raw, MessageDigest.getInstance("SHA-256"))) {
            digestStream.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(digestStream.getMessageDigest().digest());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read knowledge file", e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private int nextVersionNumber(KnowledgeDocument document) {
        return versionRepository.findByDocumentIdOrderByVersionNumberDesc(document.getId()).stream()
                .mapToInt(KnowledgeDocumentVersion::getVersionNumber)
                .max()
                .orElse(0) + 1;
    }

    private List<KnowledgeDocumentVersion> publishedVersions(KnowledgeDocument document) {
        return versionRepository.findByDocumentIdOrderByVersionNumberDesc(document.getId()).stream()
                .filter(version -> version.getStatus() == KnowledgeDocumentVersionStatus.PUBLISHED)
                .toList();
    }

    KnowledgeDocumentVersion currentVersion(KnowledgeDocument document) {
        Long versionId = document.getPublishedVersionId();
        return (versionId == null ? java.util.Optional.<KnowledgeDocumentVersion>empty() : versionRepository.findById(versionId))
                .filter(version -> version.getStatus() == KnowledgeDocumentVersionStatus.PUBLISHED)
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.version.notFound", "current"));
    }

    private KnowledgeDocumentVersion findPublishedVersion(KnowledgeDocument document, int versionNumber) {
        return versionRepository.findByDocumentIdAndVersionNumber(document.getId(), versionNumber)
                .filter(version -> version.getStatus() == KnowledgeDocumentVersionStatus.PUBLISHED)
                .orElseThrow(() -> new DomainNotFoundException("error.knowledge.version.notFound", versionNumber));
    }

    // ---------------------------------------------------------------- slugs

    private String resolveNewBaseSlug(Long namespaceId, String requestedSlug, String displayName) {
        if (requestedSlug != null && !requestedSlug.isBlank()) {
            String slug = requestedSlug.strip();
            SlugValidator.validate(slug);
            if (baseRepository.existsByNamespaceIdAndSlug(namespaceId, slug)) {
                throw new DomainConflictException("error.knowledge.base.slugExists", slug);
            }
            return slug;
        }
        String candidate = SlugValidator.normalize(displayName);
        try {
            SlugValidator.validate(candidate);
            if (!baseRepository.existsByNamespaceIdAndSlug(namespaceId, candidate)) {
                return candidate;
            }
        } catch (DomainBadRequestException ignored) {
            // Fall through to a generated slug when the display name cannot form one.
        }
        String generated;
        do {
            generated = "kb-" + randomHex(4);
        } while (baseRepository.existsByNamespaceIdAndSlug(namespaceId, generated));
        return generated;
    }

    private String newDocumentSlug(Long baseId) {
        String slug;
        do {
            slug = randomHex(8);
        } while (documentRepository.existsByKnowledgeBaseIdAndSlug(baseId, slug));
        return slug;
    }

    private static String randomHex(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return HexFormat.of().formatHex(buffer);
    }

    private String normalizeDisplayName(String displayName) {
        String value = displayName == null ? "" : displayName.strip();
        if (value.isEmpty() || value.length() > MAX_DISPLAY_NAME_LENGTH) {
            throw new DomainBadRequestException("error.knowledge.base.displayNameInvalid", MAX_DISPLAY_NAME_LENGTH);
        }
        return value;
    }

    private static Sort sortFor(String sort) {
        if ("title".equalsIgnoreCase(sort)) {
            return Sort.by(Sort.Order.asc("title"), Sort.Order.desc("id"));
        }
        if ("created".equalsIgnoreCase(sort)) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        return Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"));
    }

    // ---------------------------------------------------------------- mapping

    private Map<Long, KnowledgeBaseStats> statsFor(List<Long> baseIds) {
        return documentRepository.statsByKnowledgeBaseIds(baseIds).stream()
                .collect(Collectors.toMap(KnowledgeBaseStats::knowledgeBaseId, Function.identity()));
    }

    private KnowledgeBaseResponse toBaseResponse(BaseContext context, KnowledgeBaseStats stats, Caller caller) {
        KnowledgeBase base = context.base();
        Instant updatedAt = base.getUpdatedAt();
        if (stats != null && stats.lastUpdatedAt() != null && (updatedAt == null || stats.lastUpdatedAt().isAfter(updatedAt))) {
            updatedAt = stats.lastUpdatedAt();
        }
        boolean sharingEnabled = base.hasActiveShareAt(clock.instant());
        return new KnowledgeBaseResponse(
                base.getId(),
                context.namespace().getSlug(),
                context.namespace().getDisplayName(),
                base.getSlug(),
                base.getDisplayName(),
                base.getDescription(),
                base.getStatus().name(),
                stats == null ? 0 : stats.documentCount(),
                updatedAt,
                accessPolicy.canManageBase(context.namespace(), base, context.role(), caller.platformRoles()),
                memberPolicy.canEdit(context.namespace().getId(), caller.userId(), caller.platformRoles()) && accessPolicy.canContribute(context.namespace(), base, context.role(), caller.platformRoles()),
                sharingEnabled,
                sharingEnabled && base.isShareRootFiles());
    }

    private KnowledgeFolderResponse toFolderResponse(BaseContext context, KnowledgeFolder folder, long documentCount, Caller caller) {
        boolean canEdit = memberPolicy.canEdit(context.namespace().getId(), caller.userId(), caller.platformRoles());
        return toFolderResponse(context, folder, documentCount, caller, canEdit);
    }

    private KnowledgeFolderResponse toFolderResponse(BaseContext context, KnowledgeFolder folder, long documentCount,
                                                     Caller caller, boolean canEdit) {
        return new KnowledgeFolderResponse(folder.getId(), folder.getParentId(), folder.getName(), documentCount,
                canEdit && accessPolicy.canManageFolder(context.namespace(), context.base(), folder, caller.userId(),
                        context.role(), caller.platformRoles()), folder.getShareVisibility());
    }

    /** Maps files with the context of the knowledge base each belongs to; files outside {@code contexts} are skipped. */
    private List<KnowledgeDocumentResponse> toDocumentResponses(Map<Long, BaseContext> contexts,
                                                                List<KnowledgeDocument> documents,
                                                                Caller caller) {
        if (documents.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgeDocumentVersion> versions = publishedVersions(documents);
        Map<String, String> names = userNames(documents.stream().map(KnowledgeDocument::getOwnerId).toList());
        Map<Long, MemberResourcePolicy.FilePermissions> permissions = new java.util.HashMap<>();
        List<KnowledgeDocumentResponse> result = new ArrayList<>();
        for (KnowledgeDocument document : documents) {
            KnowledgeDocumentVersion version = versions.get(document.getPublishedVersionId());
            BaseContext context = contexts.get(document.getKnowledgeBaseId());
            if (version != null && context != null) {
                var filePermissions = permissions.computeIfAbsent(context.namespace().getId(),
                        namespaceId -> memberPolicy.filePermissions(namespaceId, caller.userId(), caller.platformRoles()));
                result.add(toDocumentResponse(context, document, version, names, caller, filePermissions));
            }
        }
        return result;
    }

    private Map<Long, KnowledgeDocumentVersion> publishedVersions(List<KnowledgeDocument> documents) {
        if (documents.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = documents.stream().map(KnowledgeDocument::getPublishedVersionId)
                .filter(Objects::nonNull).toList();
        return versionRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(KnowledgeDocumentVersion::getId, Function.identity()));
    }

    private KnowledgeDocumentResponse toDocumentResponse(BaseContext context,
                                                         KnowledgeDocument document,
                                                         KnowledgeDocumentVersion version,
                                                         Map<String, String> names,
                                                         Caller caller) {
        var permissions = memberPolicy.filePermissions(context.namespace().getId(), caller.userId(), caller.platformRoles());
        return toDocumentResponse(context, document, version, names, caller, permissions);
    }

    private KnowledgeDocumentResponse toDocumentResponse(BaseContext context,
                                                         KnowledgeDocument document,
                                                         KnowledgeDocumentVersion version,
                                                         Map<String, String> names,
                                                         Caller caller,
                                                         MemberResourcePolicy.FilePermissions permissions) {
        String extension = document.getFileExtension() != null
                ? document.getFileExtension()
                : filePolicy.extensionOf(version.getSourceFilename());
        return new KnowledgeDocumentResponse(
                document.getId(),
                document.getKnowledgeBaseId(),
                document.getFolderId(),
                document.getTitle(),
                document.getDescription(),
                version.getSourceFilename(),
                extension,
                version.getContentType(),
                version.getSizeBytes(),
                version.getVersionNumber(),
                filePolicy.previewKindFor(extension).name(),
                user(document.getOwnerId(), names),
                document.getCreatedAt(),
                document.getUpdatedAt(),
                permissions.canEdit() && accessPolicy.canManageDocument(context.namespace(), context.base(), document, caller.userId(),
                        context.role(), caller.platformRoles()),
                permissions.canDownload());
    }

    private KnowledgeDocumentVersionResponse toVersionResponse(KnowledgeDocumentVersion version,
                                                               Map<String, String> names,
                                                               Long currentVersionId) {
        return new KnowledgeDocumentVersionResponse(
                version.getId(),
                version.getVersionNumber(),
                version.getSourceFilename(),
                version.getContentType(),
                version.getSizeBytes(),
                version.getSha256(),
                version.getChangeNote(),
                user(version.getCreatedBy(), names),
                version.getCreatedAt(),
                Objects.equals(version.getId(), currentVersionId));
    }

    private List<KnowledgeFolderPathItem> folderPath(Long baseId, Long folderId) {
        if (folderId == null) {
            return List.of();
        }
        Map<Long, KnowledgeFolder> folders = folderRepository.findByKnowledgeBaseId(baseId).stream()
                .collect(Collectors.toMap(KnowledgeFolder::getId, Function.identity()));
        return folderPath(folders, folderId);
    }

    private List<KnowledgeFolderPathItem> folderPath(Map<Long, KnowledgeFolder> folders, Long folderId) {
        List<KnowledgeFolderPathItem> path = new ArrayList<>();
        Long current = folderId;
        while (current != null && folders.containsKey(current) && path.size() <= folders.size()) {
            KnowledgeFolder folder = folders.get(current);
            path.add(0, new KnowledgeFolderPathItem(folder.getId(), folder.getName()));
            current = folder.getParentId();
        }
        return path;
    }

    private Map<String, String> userNames(Collection<String> userIds) {
        List<String> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userAccountRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(UserAccount::getId,
                        account -> account.getDisplayName() == null ? account.getId() : account.getDisplayName(),
                        (left, right) -> left));
    }

    private static KnowledgeUserResponse user(String userId, Map<String, String> names) {
        return new KnowledgeUserResponse(userId, names.getOrDefault(userId, userId));
    }

    private void recordAudit(Caller caller,
                             String action,
                             String targetType,
                             Long targetId,
                             AuditRequestContext audit,
                             String detailJson) {
        auditLogService.record(
                caller.userId(),
                action,
                targetType,
                targetId,
                requestIdAccessor.current(),
                audit != null ? audit.clientIp() : null,
                audit != null ? audit.userAgent() : null,
                detailJson);
    }
}
