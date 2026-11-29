package com.iflytek.skillhub.service.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.iflytek.skillhub.domain.audit.AuditLogService;
import com.iflytek.skillhub.domain.knowledge.KnowledgeAccessPolicy;
import com.iflytek.skillhub.domain.knowledge.KnowledgeAttachmentRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeAttachment;
import com.iflytek.skillhub.domain.knowledge.KnowledgeMarkdownPolicy;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBase;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBaseRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocument;
import com.iflytek.skillhub.domain.knowledge.KnowledgeBaseStatus;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentSearch;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentShare;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentShareRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentStatus;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentVersion;
import com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentVersionRepository;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFilePolicy;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFolder;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFolderShareVisibility;
import com.iflytek.skillhub.domain.knowledge.KnowledgePreviewKind;
import com.iflytek.skillhub.domain.knowledge.KnowledgeFolderRepository;
import com.iflytek.skillhub.domain.namespace.Namespace;
import com.iflytek.skillhub.domain.namespace.NamespaceRepository;
import com.iflytek.skillhub.domain.namespace.NamespaceRole;
import com.iflytek.skillhub.domain.namespace.NamespaceStatus;
import com.iflytek.skillhub.domain.namespace.NamespaceType;
import com.iflytek.skillhub.domain.shared.exception.DomainForbiddenException;
import com.iflytek.skillhub.domain.shared.exception.DomainNotFoundException;
import com.iflytek.skillhub.domain.storage.StorageQuotaExceededException;
import com.iflytek.skillhub.domain.storage.StorageQuotaGuard;
import com.iflytek.skillhub.domain.user.UserAccountRepository;
import com.iflytek.skillhub.dto.VisitorShareExpiration;
import com.iflytek.skillhub.dto.knowledge.KnowledgeDocumentResponse;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeShareRequest;
import com.iflytek.skillhub.dto.knowledge.UpdateKnowledgeDocumentShareRequest;
import com.iflytek.skillhub.observability.RequestIdAccessor;
import com.iflytek.skillhub.storage.ObjectStorageService;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.iflytek.skillhub.service.AuditRequestContext;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class KnowledgeAppServiceTest {

    @Test
    void globalKnowledgeIsAbsentFromMemberListsAndDirectLinks() {
        namespace.setType(NamespaceType.GLOBAL);
        when(baseRepository.findByNamespaceIdInAndStatus(any(), eq(KnowledgeBaseStatus.ACTIVE))).thenReturn(List.of(base));
        when(namespaceRepository.findByIdIn(any())).thenReturn(List.of(namespace));
        assertThat(service.listBases(member("alice"))).isEmpty();
        assertThatThrownBy(() -> service.getBase("team-a", "handbook", member("alice")))
                .isInstanceOf(DomainNotFoundException.class);
        when(baseRepository.findByStatus(KnowledgeBaseStatus.ACTIVE)).thenReturn(List.of(base));
        assertThat(service.listBases(new KnowledgeAppService.Caller("admin", Map.of(), Set.of("SUPER_ADMIN"))))
                .hasSize(1);
    }

    private static final long NAMESPACE_ID = 7L;

    private final NamespaceRepository namespaceRepository = mock(NamespaceRepository.class);
    private final KnowledgeBaseRepository baseRepository = mock(KnowledgeBaseRepository.class);
    private final KnowledgeFolderRepository folderRepository = mock(KnowledgeFolderRepository.class);
    private final KnowledgeDocumentRepository documentRepository = mock(KnowledgeDocumentRepository.class);
    private final KnowledgeDocumentVersionRepository versionRepository = mock(KnowledgeDocumentVersionRepository.class);
    private final KnowledgeAttachmentRepository attachmentRepository = mock(KnowledgeAttachmentRepository.class);
    private final UserAccountRepository userAccountRepository = mock(UserAccountRepository.class);
    private final ObjectStorageService storageService = mock(ObjectStorageService.class);
    private final AuditLogService auditLogService = mock(AuditLogService.class);
    private final KnowledgeTextService textService = mock(KnowledgeTextService.class);
    private final StorageQuotaGuard storageQuotaGuard = mock(StorageQuotaGuard.class);
    private final Clock clock = mock(Clock.class);
    private final KnowledgeDocumentShareRepository documentShares = mock(KnowledgeDocumentShareRepository.class);

    private final com.iflytek.skillhub.domain.namespace.NamespaceMemberRepository members = mock(com.iflytek.skillhub.domain.namespace.NamespaceMemberRepository.class);
    private final com.iflytek.skillhub.domain.namespace.MemberResourcePolicy memberPolicy = new com.iflytek.skillhub.domain.namespace.MemberResourcePolicy(members);
    private KnowledgeAppService service;
    private Namespace namespace;
    private KnowledgeBase base;

    @BeforeEach
    void setUp() throws Exception {
        when(clock.instant()).thenReturn(Instant.parse("2026-11-26T00:00:00Z"));
        service = new KnowledgeAppService(namespaceRepository, baseRepository, folderRepository, documentRepository,
                versionRepository, attachmentRepository, userAccountRepository, new KnowledgeAccessPolicy(), new KnowledgeFilePolicy(),
                new KnowledgeMarkdownPolicy(new KnowledgeFilePolicy()),
                storageService, auditLogService, new RequestIdAccessor(), memberPolicy, textService, storageQuotaGuard, clock, documentShares);
        when(members.findByNamespaceIdAndUserId(eq(NAMESPACE_ID), anyString())).thenAnswer(invocation -> Optional.of(new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, invocation.getArgument(1), NamespaceRole.MEMBER)));

        namespace = new Namespace("team-a", "Team A", "owner");
        namespace.setType(NamespaceType.TEAM);
        namespace.setStatus(NamespaceStatus.ACTIVE);
        setId(namespace, NAMESPACE_ID);
        base = new KnowledgeBase(NAMESPACE_ID, "handbook", "Handbook", null, "owner");
        setId(base, 11L);

        when(namespaceRepository.findBySlug("team-a")).thenReturn(Optional.of(namespace));
        when(namespaceRepository.findById(NAMESPACE_ID)).thenReturn(Optional.of(namespace));
        when(baseRepository.findByNamespaceIdAndSlug(NAMESPACE_ID, "handbook")).thenReturn(Optional.of(base));
        when(baseRepository.findByNamespaceIdAndSlugForUpdate(NAMESPACE_ID, "handbook")).thenReturn(Optional.of(base));
        when(baseRepository.findById(11L)).thenReturn(Optional.of(base));
        when(folderRepository.findByKnowledgeBaseId(11L)).thenReturn(List.of());
        when(userAccountRepository.findByIdIn(any())).thenReturn(List.of());
    }

    @Test
    void downloadManifestRejectsMembersWithoutDownloadPermissionBeforeListingAnyFiles() {
        var readOnly = new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, "bob", NamespaceRole.MEMBER);
        readOnly.setCanDownload(false);
        when(members.findByNamespaceIdAndUserId(NAMESPACE_ID, "bob")).thenReturn(Optional.of(readOnly));

        assertThatThrownBy(() -> service.downloadManifest("team-a", "handbook", null, 0, 50, member("bob")))
                .isInstanceOf(DomainForbiddenException.class);
        verifyNoInteractions(documentRepository, versionRepository, storageService);
    }

    @Test
    void listingFilesCanLimitResultsToTheRootOrOneFolder() throws Exception {
        var parent = withId(new KnowledgeFolder(11L, null, "Project", "alice"), 40L);
        var child = withId(new KnowledgeFolder(11L, 40L, "Weekly reports", "alice"), 51L);
        when(folderRepository.findByKnowledgeBaseId(11L)).thenReturn(List.of(parent, child));
        when(documentRepository.search(any(), any())).thenReturn(org.springframework.data.domain.Page.empty());

        service.listDocuments("team-a", "handbook", new KnowledgeAppService.DocumentFilter(
                null, false, null, null, null, null, null, "updated", 0, 20), member("alice"));
        service.listDocuments("team-a", "handbook", new KnowledgeAppService.DocumentFilter(
                40L, false, null, null, null, null, null, "updated", 0, 20), member("alice"));
        service.listDocuments("team-a", "handbook", new KnowledgeAppService.DocumentFilter(
                40L, true, "report", null, null, null, null, "updated", 0, 20), member("alice"));

        var filters = ArgumentCaptor.forClass(KnowledgeDocumentSearch.class);
        verify(documentRepository, org.mockito.Mockito.times(3)).search(filters.capture(), any());
        var searches = filters.getAllValues();
        assertThat(searches.get(0).rootOnly()).isTrue();
        assertThat(searches.get(1).rootOnly()).isFalse();
        assertThat(searches.get(1).folderIds()).containsExactly(40L);
        assertThat(searches.get(2).rootOnly()).isFalse();
        assertThat(searches.get(2).folderIds()).containsExactlyInAnyOrder(40L, 51L);
    }

    @Test
    void onlyAdministratorsCanEnableSharingAndDisablingRevokesTheUrl() throws Exception {
        var folder = withId(new KnowledgeFolder(11L, null, "Public files", "alice"), 21L);
        when(folderRepository.findById(21L)).thenReturn(Optional.of(folder));
        var settings = new UpdateKnowledgeShareRequest(true,
                List.of(new UpdateKnowledgeShareRequest.FolderSetting(21L, KnowledgeFolderShareVisibility.PUBLIC)), null, null);
        var admin = new KnowledgeAppService.Caller("admin", Map.of(), Set.of("SUPER_ADMIN"));

        assertThatThrownBy(() -> service.updateShareSettings("team-a", "handbook", settings, member("alice"), null))
                .isInstanceOf(DomainForbiddenException.class);
        assertThat(base.getShareId()).isNull();
        assertThat(folder.getShareVisibility()).isEqualTo(KnowledgeFolderShareVisibility.INHERIT);

        var first = service.updateShareSettings("team-a", "handbook", settings, admin, null).shareId();
        assertThat(first).isNotNull();
        assertThat(folder.getShareVisibility()).isEqualTo(KnowledgeFolderShareVisibility.PUBLIC);
        assertThat(service.updateShareSettings("team-a", "handbook", settings, admin, null).shareId()).isEqualTo(first);
        assertThat(service.updateShareSettings("team-a", "handbook",
                new UpdateKnowledgeShareRequest(false, List.of(), null, null), admin, null).shareId()).isNull();
        assertThat(service.updateShareSettings("team-a", "handbook", settings, admin, null).shareId()).isNotEqualTo(first);
    }

    @Test
    void expirationAppliesToEveryReadAndRenewalAfterExpiryReplacesTheLink() {
        var admin = new KnowledgeAppService.Caller("admin", Map.of(), Set.of("SUPER_ADMIN"));
        var guest = new KnowledgeAppService.Caller(null, Map.of(), Set.of());
        var expiresAt = clock.instant().plusSeconds(60);
        var update = new UpdateKnowledgeShareRequest(true, List.of(), new VisitorShareExpiration(expiresAt), null);
        var initial = service.updateShareSettings("team-a", "handbook", update, admin, null);
        when(baseRepository.findByShareId(UUID.fromString(initial.shareId()))).thenReturn(Optional.of(base));
        var shares = new KnowledgeShareAppService(baseRepository, namespaceRepository, folderRepository, documentRepository,
                versionRepository, new KnowledgeAccessPolicy(), new KnowledgeFilePolicy(), service, clock, documentShares);

        assertThat(shares.getShare(initial.shareId(), guest).expiresAt()).isEqualTo(expiresAt);
        var unchanged = new UpdateKnowledgeShareRequest(true, List.of(), null, null);
        assertThat(service.updateShareSettings("team-a", "handbook", unchanged, admin, null)).isEqualTo(initial);

        when(clock.instant()).thenReturn(expiresAt);
        assertThatThrownBy(() -> shares.getShare(initial.shareId(), guest)).isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> shares.listFiles(initial.shareId(), null, null, 0, 20)).isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> shares.openFile(initial.shareId(), 21L, null)).isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> shares.openImage(initial.shareId(), 21L, 1L, null)).isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> service.updateShareSettings("team-a", "handbook", update, admin, null))
                .hasMessage("error.knowledge.share.expiration.future");
        assertThat(service.updateShareSettings("team-a", "handbook", unchanged, admin, null)).isEqualTo(initial);

        var renewed = service.updateShareSettings("team-a", "handbook",
                new UpdateKnowledgeShareRequest(true, List.of(), new VisitorShareExpiration(null), null), admin, null);
        assertThat(renewed.expiresAt()).isNull();
        assertThat(renewed.shareId()).isNotEqualTo(initial.shareId());
    }

    @Test
    void rootSharingIsOptInAndAStandaloneLinkCannotOpenAnotherFile() throws Exception {
        var admin = new KnowledgeAppService.Caller("admin", Map.of(), Set.of("SUPER_ADMIN"));
        var guest = new KnowledgeAppService.Caller(null, Map.of(), Set.of());
        var document = withId(new KnowledgeDocument(11L, null, "report", "Report", null, "alice"), 21L);
        var version = withId(new KnowledgeDocumentVersion(21L, 1, "key", "text/plain", "report.txt", 1, "sha", null, "alice"), 31L);
        version.publishDirectly("alice");
        document.publish(version, "txt");
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(version));
        var library = service.updateShareSettings("team-a", "handbook",
                new UpdateKnowledgeShareRequest(true, List.of(), null, null), admin, null);
        when(baseRepository.findByShareId(UUID.fromString(library.shareId()))).thenReturn(Optional.of(base));
        var shares = new KnowledgeShareAppService(baseRepository, namespaceRepository, folderRepository, documentRepository,
                versionRepository, new KnowledgeAccessPolicy(), new KnowledgeFilePolicy(), service, clock, documentShares);
        assertThatThrownBy(() -> shares.getFile(library.shareId(), 21L)).isInstanceOf(DomainNotFoundException.class);

        assertThatThrownBy(() -> service.updateDocumentShareSettings(21L,
                new UpdateKnowledgeDocumentShareRequest(true, null), member("alice"), null))
                .isInstanceOf(DomainForbiddenException.class);
        when(documentShares.save(any(KnowledgeDocumentShare.class))).thenAnswer(invocation -> {
            KnowledgeDocumentShare created = invocation.getArgument(0);
            when(documentShares.findByShareId(created.getShareId())).thenReturn(Optional.of(created));
            return created;
        });
        var file = service.updateDocumentShareSettings(21L, new UpdateKnowledgeDocumentShareRequest(true, null), admin, null);
        var overview = shares.getShare(file.shareId(), guest);
        assertThat(overview.documentId()).isEqualTo(21L);
        assertThat(overview.folders()).isEmpty();
        assertThat(overview.memberWorkspace()).isNull();
        assertThat(shares.getFile(file.shareId(), 21L).folderId()).isNull();
        assertThatThrownBy(() -> shares.openFile(file.shareId(), 22L, null)).isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> shares.getFile(library.shareId(), 21L)).isInstanceOf(DomainNotFoundException.class);

        service.updateShareSettings("team-a", "handbook", new UpdateKnowledgeShareRequest(true, List.of(), null, true), admin, null);
        assertThat(shares.getFile(library.shareId(), 21L).id()).isEqualTo(21L);
    }

    @Test
    void uploadStoresFileHashesItAndPublishesFirstVersion() throws Exception {
        byte[] bytes = "# 年假".getBytes(StandardCharsets.UTF_8);
        when(documentRepository.save(any(KnowledgeDocument.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 21L));
        when(versionRepository.save(any(KnowledgeDocumentVersion.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 31L));

        KnowledgeDocumentResponse response = service.uploadDocument("team-a", "handbook",
                new KnowledgeAppService.Upload("年假制度.md", bytes.length, () -> new ByteArrayInputStream(bytes)),
                null, null, "规则", member("alice"), null);

        ArgumentCaptor<KnowledgeDocumentVersion> version = ArgumentCaptor.forClass(KnowledgeDocumentVersion.class);
        verify(versionRepository).save(version.capture());
        assertThat(version.getValue().getVersionNumber()).isEqualTo(1);
        assertThat(version.getValue().getSha256())
                .isEqualTo(java.util.HexFormat.of().formatHex(
                        java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
        assertThat(version.getValue().getContentObjectKey()).startsWith("knowledge/11/21/v1/");
        verify(storageService).putObject(eq(version.getValue().getContentObjectKey()), any(InputStream.class),
                eq((long) bytes.length), eq("text/markdown"));
        assertThat(response.title()).isEqualTo("年假制度");
        assertThat(response.previewKind()).isEqualTo("MARKDOWN");
        assertThat(response.currentVersion()).isEqualTo(1);
        verify(auditLogService).record(eq("alice"), eq("KNOWLEDGE_DOCUMENT_UPLOAD"), eq("KNOWLEDGE_DOCUMENT"),
                eq(21L), any(), any(), any(), anyString());
        verify(textService).versionPublished(21L, 31L);
    }

    @Test
    void browserUploadRejectsExistingFilenameBeforeWritingAndAfterLockingBase() {
        when(documentRepository.existsActiveFilename(11L, null, "guide.txt")).thenReturn(true);

        assertThatThrownBy(() -> service.uploadDocument("team-a", "handbook", upload("guide.txt"),
                null, null, null, member("alice"), null))
                .isInstanceOf(com.iflytek.skillhub.domain.shared.exception.DomainConflictException.class)
                .hasMessage("error.knowledge.document.nameExists");

        var order = org.mockito.Mockito.inOrder(baseRepository, documentRepository);
        order.verify(baseRepository).findByNamespaceIdAndSlugForUpdate(NAMESPACE_ID, "handbook");
        order.verify(baseRepository).findByIdForUpdate(11L);
        order.verify(documentRepository).existsActiveFilename(11L, null, "guide.txt");
        verify(storageService, never()).putObject(anyString(), any(), anyLong(), anyString());
        verify(documentRepository, never()).save(any(KnowledgeDocument.class));
        verify(versionRepository, never()).save(any(KnowledgeDocumentVersion.class));
    }

    @Test
    void uploadChecksQuotaWithFileAndImageBytesBeforeWritingAnything() {
        var markdown = new KnowledgeAppService.MarkdownUpload("pack/guide.md",
                List.of(new KnowledgeAppService.Upload("a.png", 30, () -> new ByteArrayInputStream(new byte[30]))),
                List.of("pack/a.png"));
        doThrow(new StorageQuotaExceededException(100, 80, 50)).when(storageQuotaGuard).assertCanStore("alice", 50L);

        assertThatThrownBy(() -> service.uploadDocument("team-a", "handbook",
                new KnowledgeAppService.Upload("guide.md", 20, () -> new ByteArrayInputStream(new byte[20])),
                markdown, null, null, null, member("alice"), null))
                .isInstanceOf(StorageQuotaExceededException.class);

        verify(storageService, never()).putObject(anyString(), any(), anyLong(), anyString());
        verify(documentRepository, never()).save(any(KnowledgeDocument.class));
        verify(versionRepository, never()).save(any(KnowledgeDocumentVersion.class));
    }

    @Test
    void newVersionOverQuotaIsRejectedBeforeStorageAndCarriedImagesAreNotCounted() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "guide", "Guide", null, "alice"), 21L);
        KnowledgeDocumentVersion original = withId(new KnowledgeDocumentVersion(21L, 1, "key", "text/markdown", "guide.md", 1, "sha", null, "alice"), 31L);
        original.publishDirectly("alice");
        original.setSourcePath("pack/guide.md");
        document.publish(original, "md");
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(original));
        when(attachmentRepository.findByDocumentVersionId(31L)).thenReturn(List.of(
                new KnowledgeAttachment(31L, "pack/a.png", "a.png", "image/png", 500, "sha", "original-image")));
        doThrow(new StorageQuotaExceededException(100, 100, 1)).when(storageQuotaGuard).assertCanStore("alice", 1L);

        assertThatThrownBy(() -> service.uploadVersion(21L, upload("guide.md"), null, member("alice"), null))
                .isInstanceOf(StorageQuotaExceededException.class);

        verify(storageQuotaGuard).assertCanStore("alice", 1L);
        verify(storageService, never()).putObject(anyString(), any(), anyLong(), anyString());
        verify(versionRepository, never()).save(any(KnowledgeDocumentVersion.class));
    }

    @Test
    void nonMembersSeeKnowledgeBasesAsNotFound() {
        KnowledgeAppService.Caller outsider = new KnowledgeAppService.Caller("mallory", Map.of(), Set.of());

        assertThatThrownBy(() -> service.getBase("team-a", "handbook", outsider))
                .isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> service.uploadDocument("team-a", "handbook",
                new KnowledgeAppService.Upload("a.pdf", 1, () -> new ByteArrayInputStream(new byte[]{1})),
                null, null, null, outsider, null))
                .isInstanceOf(DomainNotFoundException.class);
        verify(storageService, never()).putObject(anyString(), any(), anyLong(), anyString());
        assertThat(service.listBases(outsider)).isEmpty();
    }

    @Test
    void membersCannotDeleteFilesOwnedByOthers() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "abc", "Doc", null, "alice"), 21L);
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));

        assertThatThrownBy(() -> service.deleteDocument(21L, member("bob"), null))
                .isInstanceOf(DomainForbiddenException.class);

        service.deleteDocument(21L, member("alice"), null);
        assertThat(document.getStatus()).isEqualTo(KnowledgeDocumentStatus.ARCHIVED);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"md", "mdx"})
    void markdownUploadStoresImagesInTheSameVersionAndPreservesSource(String extension) throws Exception {
        when(documentRepository.save(any(KnowledgeDocument.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 21L));
        when(versionRepository.save(any(KnowledgeDocumentVersion.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 31L));
        service.uploadDocument("team-a", "handbook", upload("guide." + extension),
                new KnowledgeAppService.MarkdownUpload("package/docs/guide." + extension, List.of(upload("a.png")), List.of("package/images/a.png")),
                null, null, null, member("alice"), null);
        var image = ArgumentCaptor.forClass(KnowledgeAttachment.class);
        verify(attachmentRepository).save(image.capture());
        assertThat(image.getValue().getDocumentVersionId()).isEqualTo(31L);
        assertThat(image.getValue().getRelativePath()).isEqualTo("package/images/a.png");
        assertThat(image.getValue().getObjectKey()).startsWith("knowledge/11/21/v1/images/");
        var version = ArgumentCaptor.forClass(KnowledgeDocumentVersion.class);
        verify(versionRepository).save(version.capture());
        assertThat(version.getValue().getSourcePath()).isEqualTo("package/docs/guide." + extension);
    }

    @Test
    void imageReadsRequireMembershipAndTheRequestedPublishedVersion() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "guide", "Guide", null, "alice"), 21L);
        KnowledgeDocumentVersion version = withId(new KnowledgeDocumentVersion(21L, 1, "key", "text/markdown", "guide.md", 1, "sha", null, "alice"), 31L);
        version.publishDirectly("alice");
        document.publish(version, "md");
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(version));
        when(attachmentRepository.findById(41L)).thenReturn(Optional.of(new KnowledgeAttachment(99L, "a.png", "a.png", "image/png", 1, "sha", "image-key")));
        assertThatThrownBy(() -> service.openImage(21L, 41L, null, member("alice")))
                .isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> service.listImages(21L, null, new KnowledgeAppService.Caller("outsider", Map.of(), Set.of())))
                .isInstanceOf(DomainNotFoundException.class);
        when(attachmentRepository.findById(41L)).thenReturn(Optional.of(new KnowledgeAttachment(31L, "a.png", "a.png", "image/png", 1, "sha", "image-key")));
        assertThat(service.openImage(21L, 41L, null, member("alice")).contentType()).isEqualTo("image/png");
        var readOnly = new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, "bob", NamespaceRole.MEMBER);
        readOnly.setCanDownload(false);
        when(members.findByNamespaceIdAndUserId(NAMESPACE_ID, "bob")).thenReturn(Optional.of(readOnly));
        assertThatThrownBy(() -> service.openImage(21L, 41L, null, member("bob"))).isInstanceOf(DomainForbiddenException.class);
        assertThatThrownBy(() -> service.listImages(21L, null, member("bob"))).isInstanceOf(DomainForbiddenException.class);
    }

    private static KnowledgeAppService.Upload upload(String filename) {
        return new KnowledgeAppService.Upload(filename, 1, () -> new ByteArrayInputStream(new byte[]{1}));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"md", "mdx"})
    void newVersionsKeepUnchangedImagesAndRestoresUseTheOriginalImages(String extension) throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "guide", "Guide", null, "alice"), 21L);
        KnowledgeDocumentVersion original = withId(new KnowledgeDocumentVersion(21L, 1, "key", "text/markdown", "guide." + extension, 1, "sha", null, "alice"), 31L);
        original.publishDirectly("alice");
        original.setSourcePath("pack/guide." + extension);
        document.publish(original, extension);
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(original));
        when(versionRepository.findByDocumentIdAndVersionNumber(21L, 1)).thenReturn(Optional.of(original));
        when(versionRepository.findByDocumentIdOrderByVersionNumberDesc(21L)).thenReturn(List.of(original));
        when(versionRepository.save(any(KnowledgeDocumentVersion.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 32L));
        var oldImage = new KnowledgeAttachment(31L, "pack/a.png", "a.png", "image/png", 1, "sha", "original-image");
        when(attachmentRepository.findByDocumentVersionId(31L)).thenReturn(List.of(oldImage));
        service.uploadVersion(21L, upload("guide." + extension), null, member("alice"), null);
        var image = ArgumentCaptor.forClass(KnowledgeAttachment.class);
        verify(attachmentRepository).save(image.capture());
        assertThat(image.getValue().getDocumentVersionId()).isEqualTo(32L);
        assertThat(image.getValue().getObjectKey()).isEqualTo("original-image");
        org.mockito.Mockito.clearInvocations(attachmentRepository);
        service.restoreVersion(21L, 1, null, member("alice"), null);
        verify(attachmentRepository).save(image.capture());
        assertThat(image.getValue().getObjectKey()).isEqualTo("original-image");
        assertThat(image.getValue().getRelativePath()).isEqualTo("pack/a.png");
        // Each new current version, uploaded or restored, gets its own text extraction.
        verify(textService, org.mockito.Mockito.times(2)).versionPublished(21L, 32L);
    }

    @Test
    void previewsRequireMembershipPublishedVersionsAndTheDownloadCapability() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "office", "Office", null, "alice"), 21L);
        KnowledgeDocumentVersion first = withId(new KnowledgeDocumentVersion(21L, 1, "original", "application/msword", "a.docx", 1, "sha", null, "alice"), 31L);
        KnowledgeDocumentVersion second = withId(new KnowledgeDocumentVersion(21L, 2, "changed", "application/msword", "a.docx", 1, "other-sha", null, "alice"), 32L);
        KnowledgeDocumentVersion draft = withId(new KnowledgeDocumentVersion(21L, 3, "draft", "application/msword", "a.docx", 1, "draft-sha", null, "alice"), 33L);
        first.publishDirectly("alice");
        second.publishDirectly("alice");
        document.publish(first, "docx");
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(first));
        when(versionRepository.findByDocumentIdAndVersionNumber(21L, 1)).thenReturn(Optional.of(first));
        when(versionRepository.findByDocumentIdAndVersionNumber(21L, 2)).thenReturn(Optional.of(second));
        when(versionRepository.findByDocumentIdAndVersionNumber(21L, 3)).thenReturn(Optional.of(draft));
        var pptx = withId(new KnowledgeDocumentVersion(21L, 4, "slides", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "a.pptx", 1, "pptx-sha", null, "alice"), 34L);
        pptx.publishDirectly("alice");
        when(versionRepository.findByDocumentIdAndVersionNumber(21L, 4)).thenReturn(Optional.of(pptx));

        // Members can download by default, so previews and downloads both work.
        assertThat(service.openContent(21L, 1, member("alice"), true, null).filename()).isEqualTo("a.docx");
        assertThat(service.openContent(21L, null, member("alice"), true, null).previewKind()).isEqualTo(KnowledgePreviewKind.OFFICE);
        assertThat(service.openContent(21L, 2, member("alice"), false, null).filename()).isEqualTo("a.docx");
        assertThat(service.openContent(21L, 4, member("alice"), true, null).previewKind()).isEqualTo(KnowledgePreviewKind.OFFICE);
        assertThatThrownBy(() -> service.openContent(21L, 3, member("alice"), true, null)).isInstanceOf(DomainNotFoundException.class);
        assertThatThrownBy(() -> service.openContent(21L, 1, new KnowledgeAppService.Caller("outsider", Map.of(), Set.of()), true, null))
                .isInstanceOf(DomainNotFoundException.class);

        // Without the download capability, inline previews are refused just like downloads.
        var readOnly = new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, "bob", NamespaceRole.MEMBER);
        readOnly.setCanDownload(false);
        when(members.findByNamespaceIdAndUserId(NAMESPACE_ID, "bob")).thenReturn(Optional.of(readOnly));
        for (Integer version : java.util.Arrays.asList(1, null, 4)) {
            assertThatThrownBy(() -> service.openContent(21L, version, member("bob"), true, null)).isInstanceOf(DomainForbiddenException.class);
            assertThatThrownBy(() -> service.openContent(21L, version, member("bob"), false, null)).isInstanceOf(DomainForbiddenException.class);
        }
        verify(storageService, never()).getObject(anyString());
        // Only granted reads are audited; refused ones never reach the audit log.
        verify(auditLogService, never()).record(eq("bob"), anyString(), anyString(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void openContent_auditsDownloadsAndPreviewsWithTheirAuthMethod() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "guide", "Guide", null, "alice"), 21L);
        KnowledgeDocumentVersion first = withId(new KnowledgeDocumentVersion(21L, 1, "key", "application/msword", "a.docx", 1, "sha", null, "alice"), 31L);
        first.publishDirectly("alice");
        document.publish(first, "docx");
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(first));

        service.openContent(21L, null, member("alice"), false, new AuditRequestContext("10.0.0.1", "browser"));
        service.openContent(21L, null, member("alice"), true, new AuditRequestContext("10.0.0.2", "mcp", 42L));

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq("alice"), eq("KNOWLEDGE_DOCUMENT_DOWNLOAD"), eq("KNOWLEDGE_DOCUMENT"),
                eq(21L), any(), eq("10.0.0.1"), eq("browser"), detail.capture());
        assertThat(detail.getValue()).contains("\"authMethod\":\"session\"").doesNotContain("apiTokenId");
        verify(auditLogService).record(eq("alice"), eq("KNOWLEDGE_DOCUMENT_PREVIEW"), eq("KNOWLEDGE_DOCUMENT"),
                eq(21L), any(), eq("10.0.0.2"), eq("mcp"), detail.capture());
        assertThat(detail.getValue()).contains("\"authMethod\":\"api_token\"").contains("\"apiTokenId\":42");
    }

    @Test
    void textPdfAndImagePreviewsAlsoRequireTheDownloadCapability() throws Exception {
        for (String filename : List.of("guide.md", "notes.txt", "manual.pdf", "diagram.png")) {
            KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "doc", "Doc", null, "alice"), 21L);
            KnowledgeDocumentVersion version = withId(new KnowledgeDocumentVersion(21L, 1, "key", "application/octet-stream",
                    filename, 1, "sha", null, "alice"), 31L);
            version.publishDirectly("alice");
            document.publish(version, filename.substring(filename.lastIndexOf('.') + 1));
            when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
            when(versionRepository.findById(31L)).thenReturn(Optional.of(version));
            when(versionRepository.findByDocumentIdAndVersionNumber(21L, 1)).thenReturn(Optional.of(version));
            assertThat(service.openContent(21L, 1, member("alice"), true, null).filename()).isEqualTo(filename);
            var readOnly = new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, "bob", NamespaceRole.MEMBER);
            readOnly.setCanDownload(false);
            when(members.findByNamespaceIdAndUserId(NAMESPACE_ID, "bob")).thenReturn(Optional.of(readOnly));
            assertThatThrownBy(() -> service.openContent(21L, 1, member("bob"), true, null)).isInstanceOf(DomainForbiddenException.class);
        }
        verify(storageService, never()).getObject(anyString());
    }

    @Test
    void legacyOfficeExcelAndHtmlAreDownloadOnly() throws Exception {
        for (String extension : List.of("doc", "ppt", "xls", "xlsx", "html", "htm")) {
            KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "excel", "Excel", null, "alice"), 21L);
            KnowledgeDocumentVersion version = withId(new KnowledgeDocumentVersion(21L, 1, "original", "application/octet-stream",
                    "a." + extension, 1, "sha", null, "alice"), 31L);
            version.publishDirectly("alice");
            document.publish(version, extension);
            when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
            when(versionRepository.findById(31L)).thenReturn(Optional.of(version));
            when(versionRepository.findByDocumentIdAndVersionNumber(21L, 1)).thenReturn(Optional.of(version));
            assertThat(service.openContent(21L, 1, member("alice")).previewKind()).isEqualTo(KnowledgePreviewKind.NONE);
            var readOnly = new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, "bob", NamespaceRole.MEMBER);
            readOnly.setCanDownload(false);
            when(members.findByNamespaceIdAndUserId(NAMESPACE_ID, "bob")).thenReturn(Optional.of(readOnly));
            assertThatThrownBy(() -> service.openContent(21L, 1, member("bob"), true, null)).isInstanceOf(DomainForbiddenException.class);

        }
        verify(storageService, never()).getObject(anyString());
    }

    @Test
    void searchCoversOnlyVisibleBasesAndReportsWhereEachFileLives() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "leave", "年假制度", null, "alice"), 21L);
        KnowledgeDocumentVersion version = withId(new KnowledgeDocumentVersion(21L, 1, "key", "application/pdf", "leave.pdf", 1, "sha", null, "alice"), 31L);
        version.publishDirectly("alice");
        document.publish(version, "pdf");
        when(baseRepository.findByNamespaceIdInAndStatus(any(), eq(KnowledgeBaseStatus.ACTIVE))).thenReturn(List.of(base));
        when(namespaceRepository.findByIdIn(any())).thenReturn(List.of(namespace));
        when(textService.search(any(), anyString(), any())).thenReturn(new PageImpl<>(
                List.of(new com.iflytek.skillhub.domain.knowledge.KnowledgeContentSearchRepository.Hit(21L, "…年假按工龄计算…")),
                PageRequest.of(0, 20), 1));
        when(documentRepository.findByIdIn(any())).thenReturn(List.of(document));
        when(textService.summaries(any())).thenReturn(Map.of());
        when(versionRepository.findByIdIn(any())).thenReturn(List.of(version));

        var page = service.searchDocuments(" 年假 ", null, false, 0, 20, member("alice"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<Long>> bases = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(textService).search(bases.capture(), eq("年假"), any());
        assertThat(bases.getValue()).containsExactly(11L);
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).singleElement().satisfies(hit -> {
            assertThat(hit.document().id()).isEqualTo(21L);
            assertThat(hit.namespace()).isEqualTo("team-a");
            assertThat(hit.namespaceDisplayName()).isEqualTo("Team A");
            assertThat(hit.knowledgeBaseSlug()).isEqualTo("handbook");
            assertThat(hit.knowledgeBaseDisplayName()).isEqualTo("Handbook");
            assertThat(hit.snippet()).isEqualTo("…年假按工龄计算…");
            assertThat(hit.summary()).isNull();
        });

        org.mockito.Mockito.clearInvocations(textService);
        assertThat(service.searchDocuments("   ", null, false, 0, 20, member("alice")).items()).isEmpty();
        assertThat(service.searchDocuments("年假", "other-team", false, 0, 20, member("alice")).items()).isEmpty();
        assertThat(service.searchDocuments("年假", null, false, 0, 20, new KnowledgeAppService.Caller("mallory", Map.of(), Set.of())).items()).isEmpty();
        verify(textService, never()).search(any(), anyString(), any());
    }

    @Test
    void memberOnlySearchLimitsSuperAdminsToTheirTeamMemberships() throws Exception {
        var otherTeam = withId(new Namespace("team-b", "Team B", "another-owner"), 8L);
        var otherBase = withId(new KnowledgeBase(8L, "files", "Files", null, "another-owner"), 12L);
        when(baseRepository.findByStatus(KnowledgeBaseStatus.ACTIVE)).thenReturn(List.of(base, otherBase));
        when(namespaceRepository.findByIdIn(any())).thenReturn(List.of(namespace, otherTeam));
        var page = PageRequest.of(0, 20);
        when(textService.search(any(), eq("handbook"), eq(page))).thenReturn(new PageImpl<>(List.of(), page, 0));
        var admin = new KnowledgeAppService.Caller("admin", Map.of(NAMESPACE_ID, NamespaceRole.MEMBER), Set.of("SUPER_ADMIN"));

        service.searchDocuments("handbook", null, true, 0, 20, admin);
        verify(textService).search(eq(Set.of(11L)), eq("handbook"), eq(page));

        service.searchDocuments("handbook", null, false, 0, 20, admin);
        verify(textService).search(eq(Set.of(11L, 12L)), eq("handbook"), eq(page));
    }

    @Test
    void superAdminCanBatchArchiveOtherMembersFiles() throws Exception {
        var first = withId(new KnowledgeDocument(11L, null, "first", "First", null, "alice"), 21L);
        var second = withId(new KnowledgeDocument(11L, null, "second", "Second", null, "bob"), 22L);
        when(documentRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(first));
        when(documentRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(second));
        var admin = new KnowledgeAppService.Caller("admin", Map.of(), Set.of("SUPER_ADMIN"));

        service.batchDeleteDocuments("team-a", "handbook", List.of(22L, 21L, 21L), admin, null);

        assertThat(first.getStatus()).isEqualTo(KnowledgeDocumentStatus.ARCHIVED);
        assertThat(second.getStatus()).isEqualTo(KnowledgeDocumentStatus.ARCHIVED);
        verify(documentRepository).save(first);
        verify(documentRepository).save(second);
        verify(auditLogService).record(eq("admin"), eq("KNOWLEDGE_DOCUMENT_DELETE"), eq("KNOWLEDGE_DOCUMENT"),
                eq(21L), any(), any(), any(), anyString());
    }

    @Test
    void batchArchiveRejectsMembersAndFilesOutsideTheSelectedBaseWithoutDeletingAnything() throws Exception {
        var first = withId(new KnowledgeDocument(11L, null, "first", "First", null, "alice"), 21L);
        var outside = withId(new KnowledgeDocument(12L, null, "outside", "Outside", null, "alice"), 22L);
        when(documentRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(first));
        when(documentRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(outside));
        var admin = new KnowledgeAppService.Caller("admin", Map.of(), Set.of("SUPER_ADMIN"));

        assertThatThrownBy(() -> service.batchDeleteDocuments("team-a", "handbook", List.of(21L), member("alice"), null))
                .isInstanceOf(DomainForbiddenException.class);
        assertThatThrownBy(() -> service.batchDeleteDocuments("team-a", "handbook", List.of(21L, 22L), admin, null))
                .isInstanceOf(DomainNotFoundException.class);

        assertThat(first.isActive()).isTrue();
        verify(documentRepository, never()).save(any());
    }

    @Test
    void extractedTextFollowsTheDownloadCapabilityAndAuditsReads() throws Exception {
        KnowledgeDocument document = withId(new KnowledgeDocument(11L, null, "guide", "Guide", null, "alice"), 21L);
        KnowledgeDocumentVersion version = withId(new KnowledgeDocumentVersion(21L, 1, "key", "application/pdf", "guide.pdf", 1, "sha", null, "alice"), 31L);
        version.publishDirectly("alice");
        document.publish(version, "pdf");
        when(documentRepository.findById(21L)).thenReturn(Optional.of(document));
        when(versionRepository.findById(31L)).thenReturn(Optional.of(version));
        var text = new com.iflytek.skillhub.domain.knowledge.KnowledgeDocumentText(31L, 21L, java.time.Instant.EPOCH);
        org.springframework.test.util.ReflectionTestUtils.setField(text, "status", "COMPLETED");
        org.springframework.test.util.ReflectionTestUtils.setField(text, "content", "## Page 1\n\n年假");
        org.springframework.test.util.ReflectionTestUtils.setField(text, "charCount", 12);
        when(textService.text(31L)).thenReturn(Optional.of(text));
        when(textService.summary(31L)).thenReturn(Optional.empty());

        var response = service.openText(21L, null, member("alice"), null);

        assertThat(response.status()).isEqualTo("COMPLETED");
        assertThat(response.content()).contains("年假");
        assertThat(response.fileName()).isEqualTo("guide.pdf");
        verify(auditLogService).record(eq("alice"), eq("KNOWLEDGE_DOCUMENT_TEXT_READ"), eq("KNOWLEDGE_DOCUMENT"),
                eq(21L), any(), any(), any(), anyString());

        var readOnly = new com.iflytek.skillhub.domain.namespace.NamespaceMember(NAMESPACE_ID, "bob", NamespaceRole.MEMBER);
        readOnly.setCanDownload(false);
        when(members.findByNamespaceIdAndUserId(NAMESPACE_ID, "bob")).thenReturn(Optional.of(readOnly));
        assertThatThrownBy(() -> service.openText(21L, null, member("bob"), null)).isInstanceOf(DomainForbiddenException.class);
        assertThatThrownBy(() -> service.openText(21L, null, new KnowledgeAppService.Caller("outsider", Map.of(), Set.of()), null))
                .isInstanceOf(DomainNotFoundException.class);
    }

    @Test
    void onlyTeamAdministratorsCanArchiveEmptyBasesAndHistoryIsRetained() {
        assertThatThrownBy(() -> service.archiveBase("team-a", "handbook", member("alice"), null))
                .isInstanceOf(DomainForbiddenException.class);
        var owner = new KnowledgeAppService.Caller("owner", Map.of(NAMESPACE_ID, NamespaceRole.OWNER), Set.of());
        when(documentRepository.statsByKnowledgeBaseIds(List.of(11L))).thenReturn(List.of(
                new com.iflytek.skillhub.domain.knowledge.KnowledgeBaseStats(11L, 1L, null)));
        assertThatThrownBy(() -> service.archiveBase("team-a", "handbook", owner, null))
                .isInstanceOf(com.iflytek.skillhub.domain.shared.exception.DomainConflictException.class);
        assertThat(base.getStatus()).isEqualTo(KnowledgeBaseStatus.ACTIVE);
        when(documentRepository.statsByKnowledgeBaseIds(List.of(11L))).thenReturn(List.of());
        service.archiveBase("team-a", "handbook", owner, null);
        assertThat(base.getStatus()).isEqualTo(KnowledgeBaseStatus.ARCHIVED);
        verify(baseRepository).save(base);
        verify(auditLogService).record(eq("owner"), eq("KNOWLEDGE_BASE_ARCHIVE"), eq("KNOWLEDGE_BASE"), eq(11L), any(), any(), any(), any());
        org.mockito.Mockito.verifyNoInteractions(storageService, versionRepository);
        assertThatThrownBy(() -> service.getBase("team-a", "handbook", owner)).isInstanceOf(DomainNotFoundException.class);
    }

    private static KnowledgeAppService.Caller member(String userId) {
        return new KnowledgeAppService.Caller(userId, Map.of(NAMESPACE_ID, NamespaceRole.MEMBER), Set.of());
    }

    private static <T> T withId(T entity, long id) throws ReflectiveOperationException {
        setId(entity, id);
        return entity;
    }

    private static void setId(Object entity, long id) throws ReflectiveOperationException {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
