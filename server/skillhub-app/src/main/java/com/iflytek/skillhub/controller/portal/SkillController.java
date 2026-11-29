package com.iflytek.skillhub.controller.portal;

import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.controller.BaseApiController;
import com.iflytek.skillhub.domain.namespace.NamespaceRole;
import com.iflytek.skillhub.domain.skill.SkillFile;
import com.iflytek.skillhub.domain.skill.SkillVersion;
import com.iflytek.skillhub.domain.skill.service.SkillDownloadService;
import com.iflytek.skillhub.domain.skill.service.SkillLifecycleProjectionService;
import com.iflytek.skillhub.domain.skill.service.SkillQueryService;
import com.iflytek.skillhub.dto.ApiResponse;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import com.iflytek.skillhub.dto.PageResponse;
import com.iflytek.skillhub.dto.ResolveVersionResponse;
import com.iflytek.skillhub.dto.SkillDetailResponse;
import com.iflytek.skillhub.dto.SkillFileResponse;
import com.iflytek.skillhub.dto.SkillLifecycleVersionResponse;
import com.iflytek.skillhub.dto.SkillVersionCompareFileResponse;
import com.iflytek.skillhub.dto.SkillVersionCompareHunkResponse;
import com.iflytek.skillhub.dto.SkillVersionCompareLineResponse;
import com.iflytek.skillhub.dto.SkillVersionCompareResponse;
import com.iflytek.skillhub.dto.SkillVersionDetailResponse;
import com.iflytek.skillhub.dto.SkillVersionResponse;
import com.iflytek.skillhub.metrics.SkillHubMetrics;
import com.iflytek.skillhub.ratelimit.RateLimit;
import com.iflytek.skillhub.service.SkillLabelAppService;
import com.iflytek.skillhub.service.ComplianceSnapshotProjectionService;
import com.iflytek.skillhub.service.SkillIntroductionService;
import com.iflytek.skillhub.service.AuditRequestContext;
import com.iflytek.skillhub.service.SkillContentAppService;
import com.iflytek.skillhub.service.SkillShareAppService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.io.InputStream;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Read-oriented skill endpoints for detail pages, lifecycle inspection, file
 * browsing, version resolution, and download delivery.
 */
@RestController
@RequestMapping({"/api/v1/skills", "/api/web/skills"})
public class SkillController extends BaseApiController {

    private final com.iflytek.skillhub.service.MemberResourceAccessService memberAccess;
    private final SkillQueryService skillQueryService;
    private final SkillContentAppService skillContentAppService;
    private final SkillLabelAppService skillLabelAppService;
    private final ComplianceSnapshotProjectionService complianceSnapshotProjectionService;
    private final SkillHubMetrics metrics;
    private final SkillIntroductionService skillIntroductionService;
    private final SkillShareAppService skillShares;

    public SkillController(
            SkillQueryService skillQueryService,
            SkillContentAppService skillContentAppService,
            SkillLabelAppService skillLabelAppService,
            ComplianceSnapshotProjectionService complianceSnapshotProjectionService,
            SkillHubMetrics metrics,
            ApiResponseFactory responseFactory,
            com.iflytek.skillhub.service.MemberResourceAccessService memberAccess,
            SkillIntroductionService skillIntroductionService,
            SkillShareAppService skillShares) {
        super(responseFactory);
        this.memberAccess = memberAccess;
        this.skillQueryService = skillQueryService;
        this.skillContentAppService = skillContentAppService;
        this.skillLabelAppService = skillLabelAppService;
        this.complianceSnapshotProjectionService = complianceSnapshotProjectionService;
        this.metrics = metrics;
        this.skillIntroductionService = skillIntroductionService;
        this.skillShares = skillShares;
    }

    /**
     * Returns the viewer-specific projection of a skill, including lifecycle
     * pointers and interaction permissions derived from the caller context.
     */
    @GetMapping("/{namespace}/{slug}")
    public ApiResponse<SkillDetailResponse> getSkillDetail(
            @PathVariable String namespace,
            @PathVariable String slug,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles,
            @AuthenticationPrincipal PlatformPrincipal principal) {

        Map<Long, NamespaceRole> namespaceRoles = userNsRoles != null ? userNsRoles : Map.of();
        boolean tokenPrincipal = principal != null && "api_token".equals(principal.oauthProvider());
        Set<String> platformRoles = principal == null || principal.platformRoles() == null || tokenPrincipal
                ? Set.of() : principal.platformRoles();
        SkillQueryService.SkillDetailDTO detail = skillQueryService.getSkillDetail(
                namespace, slug, userId, namespaceRoles);

        SkillDetailResponse response = new SkillDetailResponse(
                detail.id(),
                detail.slug(),
                detail.displayName(),
                detail.ownerId(),
                detail.ownerDisplayName(),
                detail.summary(),
                detail.visibility(),
                detail.status(),
                detail.downloadCount(),
                detail.starCount(),
                detail.subscriptionCount(),
                detail.hidden(),
                namespace,
                skillLabelAppService.listSkillLabelsBySkillId(detail.id()),
                detail.canManageLifecycle() && memberAccess.canEdit(namespace, userId, platformRoles),
                detail.canSubmitPromotion() && memberAccess.canEdit(namespace, userId, platformRoles),
                detail.canInteract(),
                detail.canReport(),
                toLifecycleVersion(detail.headlineVersion()),
                toLifecycleVersion(detail.publishedVersion()),
                toLifecycleVersion(detail.ownerPreviewVersion()),
                detail.ownerPreviewReviewComment(),
                detail.resolutionMode(),
                !tokenPrincipal && detail.publishedVersion() != null && !detail.hidden() && "ACTIVE".equals(detail.status())
                        && skillShares.canManage(detail.namespaceId(), detail.ownerId(),
                        new SkillShareAppService.Caller(userId, namespaceRoles, platformRoles)),
                memberAccess.canDownload(namespace, userId, platformRoles)
        );

        return ok("response.success.read", response);
    }

    /**
     * Lists versions visible to the caller rather than every persisted version
     * of the skill.
     */
    @GetMapping("/{namespace}/{slug}/versions")
    public ApiResponse<PageResponse<SkillVersionResponse>> listVersions(
            @PathVariable String namespace,
            @PathVariable String slug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        Page<SkillVersion> versions = skillQueryService.listVersions(
                namespace,
                slug,
                userId,
                userNsRoles != null ? userNsRoles : Map.of(),
                PageRequest.of(page, size));

        PageResponse<SkillVersionResponse> response = PageResponse.from(versions.map(v -> new SkillVersionResponse(
                v.getId(),
                v.getVersion(),
                v.getStatus().name(),
                v.getChangelog(),
                v.getFileCount(),
                v.getTotalSize(),
                v.getPublishedAt(),
                skillQueryService.isDownloadAvailable(v) && memberAccess.canDownload(namespace, userId, Set.of()),
                complianceSnapshotProjectionService.fromParsedMetadataJson(v.getParsedMetadataJson())
        )));

        return ok("response.success.read", response);
    }

    /**
     * Returns metadata for a concrete version that the current caller is
     * allowed to inspect.
     */
    @GetMapping("/{namespace}/{slug}/versions/{version}")
    public ApiResponse<SkillVersionDetailResponse> getVersionDetail(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String version,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        SkillQueryService.SkillVersionDetailDTO detail = skillQueryService.getVersionDetail(
                namespace,
                slug,
                version,
                userId,
                userNsRoles != null ? userNsRoles : Map.of()
        );

        SkillVersionDetailResponse response = new SkillVersionDetailResponse(
                detail.id(),
                detail.version(),
                detail.status(),
                detail.changelog(),
                detail.fileCount(),
                detail.totalSize(),
                detail.publishedAt(),
                detail.parsedMetadataJson(),
                detail.manifestJson(),
                complianceSnapshotProjectionService.fromParsedMetadataJson(detail.parsedMetadataJson()),
                skillIntroductionService.findByVersion(detail.id())
        );
        return ok("response.success.read", response);
    }

    @GetMapping("/{namespace}/{slug}/versions/compare")
    public ApiResponse<SkillVersionCompareResponse> compareVersions(
            @PathVariable String namespace,
            @PathVariable String slug,
            @RequestParam("from") String from,
            @RequestParam("to") String to,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        SkillQueryService.SkillVersionCompareDTO compare = skillQueryService.compareVersions(
                namespace,
                slug,
                from,
                to,
                userId,
                userNsRoles != null ? userNsRoles : Map.of()
        );

        return ok("response.success.read", toCompareResponse(compare));
    }

    /**
     * Lists packaged files for a concrete version after visibility checks have
     * been applied.
     */
    @GetMapping("/{namespace}/{slug}/versions/{version}/files")
    public ApiResponse<List<SkillFileResponse>> listFiles(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String version,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        List<SkillFile> files = skillQueryService.listFiles(
                namespace,
                slug,
                version,
                userId,
                userNsRoles != null ? userNsRoles : Map.of()
        );

        List<SkillFileResponse> response = files.stream()
                .map(f -> new SkillFileResponse(
                        f.getId(),
                        f.getFilePath(),
                        f.getFileSize(),
                        f.getContentType(),
                        f.getSha256()
                ))
                .collect(Collectors.toList());

        return ok("response.success.read", response);
    }

    @GetMapping("/{namespace}/{slug}/tags/{tagName}/files")
    public ApiResponse<List<SkillFileResponse>> listFilesByTag(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String tagName,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        List<SkillFile> files = skillQueryService.listFilesByTag(
                namespace,
                slug,
                tagName,
                userId,
                userNsRoles != null ? userNsRoles : Map.of()
        );

        List<SkillFileResponse> response = files.stream()
                .map(f -> new SkillFileResponse(
                        f.getId(),
                        f.getFilePath(),
                        f.getFileSize(),
                        f.getContentType(),
                        f.getSha256()
                ))
                .collect(Collectors.toList());

        return ok("response.success.read", response);
    }

    /**
     * Streams a single packaged file directly from object storage through the
     * application API.
     */
    @GetMapping("/{namespace}/{slug}/versions/{version}/file")
    public ResponseEntity<InputStreamResource> getFileContent(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String version,
            @RequestParam("path") String path,
            @RequestParam(defaultValue = "attachment") String disposition,
            HttpServletRequest request,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        InputStream content = skillContentAppService.fileContent(
                namespace,
                slug,
                version,
                path,
                userId,
                userNsRoles != null ? userNsRoles : Map.of(),
                AuditRequestContext.from(request)
        );

        return ResponseEntity.ok()
                .header("Cache-Control", "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new InputStreamResource(content));
    }

    @GetMapping(value = "/{namespace}/{slug}/file", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @Operation(summary = "Read one packaged skill file with a byte limit",
            description = "Defaults to the published version. Returns the resolved version and file MIME type in response headers.")
    public ResponseEntity<InputStreamResource> getBoundedFileContent(
            @PathVariable String namespace,
            @PathVariable String slug,
            @RequestParam String path,
            @RequestParam(required = false) String version,
            @RequestParam(defaultValue = "10485760") @Min(1) @Max(10485760) long maxBytes,
            HttpServletRequest request,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {
        var file = skillContentAppService.boundedFileContent(namespace, slug, version, path, maxBytes,
                userId, userNsRoles == null ? Map.of() : userNsRoles, AuditRequestContext.from(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("X-SkillHive-Version", file.version())
                .header("X-SkillHive-Content-Type", file.contentType() == null
                        ? MediaType.APPLICATION_OCTET_STREAM_VALUE : file.contentType())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new InputStreamResource(file.content()));
    }

    @GetMapping("/{namespace}/{slug}/tags/{tagName}/file")
    public ResponseEntity<InputStreamResource> getFileContentByTag(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String tagName,
            @RequestParam("path") String path,
            @RequestParam(defaultValue = "attachment") String disposition,
            HttpServletRequest request,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        InputStream content = skillContentAppService.fileContentByTag(
                namespace,
                slug,
                tagName,
                path,
                userId,
                userNsRoles != null ? userNsRoles : Map.of(),
                AuditRequestContext.from(request)
        );

        return ResponseEntity.ok()
                .header("Cache-Control", "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new InputStreamResource(content));
    }

    /**
     * Resolves a human-facing version selector to the exact version that would
     * be downloaded by the caller.
     */
    @GetMapping("/{namespace}/{slug}/resolve")
    public ApiResponse<ResolveVersionResponse> resolveVersion(
            @PathVariable String namespace,
            @PathVariable String slug,
            @RequestParam(required = false) String version,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String hash,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        SkillQueryService.ResolvedVersionDTO resolved = skillQueryService.resolveVersion(
                namespace,
                slug,
                version,
                tag,
                hash,
                userId,
                userNsRoles != null ? userNsRoles : Map.of()
        );

        ResolveVersionResponse response = new ResolveVersionResponse(
                resolved.skillId(),
                resolved.namespace(),
                resolved.slug(),
                resolved.version(),
                resolved.versionId(),
                resolved.fingerprint(),
                resolved.matched(),
                resolved.downloadUrl()
        );

        return ok("response.success.read", response);
    }

    @GetMapping("/{namespace}/{slug}/download")
    @RateLimit(category = "download", authenticated = 120, anonymous = 30)
    public ResponseEntity<InputStreamResource> downloadLatest(
            @PathVariable String namespace,
            @PathVariable String slug,
            HttpServletRequest request,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        SkillDownloadService.DownloadResult result = skillContentAppService.downloadLatest(
                namespace, slug, userId, userNsRoles != null ? userNsRoles : Map.of(), AuditRequestContext.from(request));

        return buildDownloadResponse(request, result);
    }

    @GetMapping("/{namespace}/{slug}/versions/{version}/download")
    @RateLimit(category = "download", authenticated = 120, anonymous = 30)
    public ResponseEntity<InputStreamResource> downloadVersion(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String version,
            HttpServletRequest request,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        SkillDownloadService.DownloadResult result = skillContentAppService.downloadVersion(
                namespace, slug, version, userId, userNsRoles != null ? userNsRoles : Map.of(), AuditRequestContext.from(request));

        return buildDownloadResponse(request, result);
    }

    @GetMapping("/{namespace}/{slug}/tags/{tagName}/download")
    @RateLimit(category = "download", authenticated = 120, anonymous = 30)
    public ResponseEntity<InputStreamResource> downloadByTag(
            @PathVariable String namespace,
            @PathVariable String slug,
            @PathVariable String tagName,
            HttpServletRequest request,
            @RequestAttribute(value = "userId", required = false) String userId,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> userNsRoles) {

        SkillDownloadService.DownloadResult result = skillContentAppService.downloadByTag(
                namespace, slug, tagName, userId, userNsRoles != null ? userNsRoles : Map.of(), AuditRequestContext.from(request));

        return buildDownloadResponse(request, result);
    }

    private ResponseEntity<InputStreamResource> buildDownloadResponse(HttpServletRequest request, SkillDownloadService.DownloadResult result) {
        if (shouldRedirectToPresignedUrl(request, result.presignedUrl())) {
            metrics.recordDownloadDelivery("redirect", result.fallbackBundle());
            if (result.fallbackBundle()) {
                metrics.incrementBundleMissingFallback();
            }
            return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, result.presignedUrl())
                .build();
        }

        metrics.recordDownloadDelivery("stream", result.fallbackBundle());
        if (result.fallbackBundle()) {
            metrics.incrementBundleMissingFallback();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + result.filename() + "\"")
                .contentType(MediaType.parseMediaType(result.contentType()))
                .contentLength(result.contentLength())
                .body(new InputStreamResource(result.openContent()));
    }

    private boolean shouldRedirectToPresignedUrl(HttpServletRequest request, String presignedUrl) {
        if (presignedUrl == null || presignedUrl.isBlank()) {
            return false;
        }
        if (!isSecureRequest(request)) {
            return true;
        }
        try {
            return "https".equalsIgnoreCase(URI.create(presignedUrl).getScheme());
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private boolean isSecureRequest(HttpServletRequest request) {
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        if (forwardedProto != null && !forwardedProto.isBlank()) {
            return "https".equalsIgnoreCase(forwardedProto);
        }
        return request.isSecure();
    }

    private SkillLifecycleVersionResponse toLifecycleVersion(SkillLifecycleProjectionService.VersionProjection projection) {
        if (projection == null) {
            return null;
        }
        return new SkillLifecycleVersionResponse(projection.id(), projection.version(), projection.status());
    }

    private SkillVersionCompareResponse toCompareResponse(SkillQueryService.SkillVersionCompareDTO compare) {
        return new SkillVersionCompareResponse(
                compare.from(),
                compare.to(),
                new SkillVersionCompareResponse.SkillVersionCompareSummaryResponse(
                        compare.summary().totalFiles(),
                        compare.summary().addedFiles(),
                        compare.summary().modifiedFiles(),
                        compare.summary().removedFiles(),
                        compare.summary().addedLines(),
                        compare.summary().removedLines()
                ),
                compare.files().stream().map(this::toCompareFileResponse).toList()
        );
    }

    private SkillVersionCompareFileResponse toCompareFileResponse(SkillQueryService.SkillVersionCompareFileDTO file) {
        return new SkillVersionCompareFileResponse(
                file.path(),
                file.changeType(),
                file.oldSize(),
                file.newSize(),
                file.binary(),
                file.truncated(),
                file.hunks().stream().map(this::toCompareHunkResponse).toList()
        );
    }

    private SkillVersionCompareHunkResponse toCompareHunkResponse(SkillQueryService.SkillVersionCompareHunkDTO hunk) {
        return new SkillVersionCompareHunkResponse(
                hunk.oldStart(),
                hunk.oldLines(),
                hunk.newStart(),
                hunk.newLines(),
                hunk.lines().stream().map(this::toCompareLineResponse).toList()
        );
    }

    private SkillVersionCompareLineResponse toCompareLineResponse(SkillQueryService.SkillVersionCompareLineDTO line) {
        return new SkillVersionCompareLineResponse(
                line.type(),
                line.content(),
                line.oldLineNumber(),
                line.newLineNumber()
        );
    }
}
