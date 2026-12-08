package org.dromara.repair.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.domain.R;
import org.dromara.common.web.annotation.MaskRequestParameters;
import org.dromara.repair.domain.RepairApi.*;
import org.dromara.repair.domain.RepairException;
import org.dromara.repair.domain.RepairRows.Photo;
import org.dromara.repair.service.RepairService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@RestController
@MaskRequestParameters
@RequestMapping("/repair")
public class RepairController {

    private final RepairService service;

    @InitBinder("repairForm")
    void bindRepairForm(WebDataBinder binder) {
        binder.setAllowedFields("deviceType", "deviceLocation", "faultDescription", "contactPhone",
            "version", "draftId", "draftVersion", "photoAction");
    }

    @SaCheckPermission("repair:draft:manage")
    @PostMapping(value = "/drafts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<DraftSaveResult> createDraft(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                         @ModelAttribute("repairForm") Form form, MultipartHttpServletRequest request) {
        return R.ok(service.createDraft(key, form, photos(request)));
    }

    @SaCheckPermission("repair:draft:manage")
    @GetMapping("/drafts")
    public R<PageResult<DraftSummary>> drafts(@RequestParam(required = false) String pageNum,
                                              @RequestParam(required = false) String pageSize) {
        return R.ok(service.drafts(pageNum, pageSize));
    }

    @SaCheckPermission("repair:draft:manage")
    @GetMapping("/drafts/{draftId}")
    public R<DraftDetail> draft(@PathVariable String draftId) {
        return R.ok(service.draftDetail(draftId));
    }

    @SaCheckPermission("repair:draft:manage")
    @PutMapping(value = "/drafts/{draftId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<DraftSaveResult> updateDraft(@PathVariable String draftId, @ModelAttribute("repairForm") Form form,
                                         MultipartHttpServletRequest request) {
        return R.ok(service.updateDraft(draftId, form, photos(request)));
    }

    @SaCheckPermission("repair:draft:manage")
    @DeleteMapping("/drafts/{draftId}")
    public R<Void> deleteDraft(@PathVariable String draftId, @RequestParam(required = false) String version) {
        service.deleteDraft(draftId, version);
        return R.ok();
    }

    @SaCheckPermission("repair:draft:manage")
    @GetMapping("/drafts/{draftId}/photo")
    public ResponseEntity<byte[]> draftPhoto(@PathVariable String draftId, @RequestParam(required = false) String version) {
        return image(service.draftPhoto(draftId, version));
    }

    @SaCheckPermission("repair:order:create")
    @PostMapping(value = "/orders", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<OrderSubmitResult> submit(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                       @ModelAttribute("repairForm") Form form, MultipartHttpServletRequest request) {
        return R.ok(service.submit(key, form, photos(request)));
    }

    @SaCheckPermission("repair:order:mine")
    @GetMapping("/orders/mine")
    public R<PageResult<MineOrderRow>> mine(@RequestParam(required = false) String pageNum,
                                           @RequestParam(required = false) String pageSize,
                                           @RequestParam(required = false) String deviceType,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String submittedFrom,
                                           @RequestParam(required = false) String submittedTo,
                                           @RequestParam(required = false) String sort) {
        return R.ok(service.mine(pageNum, pageSize, deviceType, status, submittedFrom, submittedTo, sort));
    }

    @SaCheckPermission("repair:order:list")
    @GetMapping("/orders")
    public R<PageResult<OperatorOrderRow>> orders(@RequestParam(required = false) String status,
                                                  @RequestParam(required = false) String pageNum,
                                                  @RequestParam(required = false) String pageSize,
                                                  @RequestParam(required = false) String reporterName,
                                                  @RequestParam(required = false) String submittedFrom,
                                                  @RequestParam(required = false) String submittedTo,
                                                  @RequestParam(required = false) String sort) {
        return R.ok(service.orders(pageNum, pageSize, status, reporterName, submittedFrom, submittedTo, sort));
    }

    @SaCheckPermission("repair:order:view")
    @GetMapping("/orders/{orderNo}")
    public R<OrderDetail> order(@PathVariable String orderNo) {
        return R.ok(service.detail(orderNo));
    }

    @SaCheckPermission("repair:order:view")
    @GetMapping("/orders/{orderNo}/photo")
    public ResponseEntity<byte[]> orderPhoto(@PathVariable String orderNo) {
        return image(service.orderPhoto(orderNo));
    }

    @SaCheckPermission("repair:order:accept")
    @PostMapping("/orders/{orderNo}/accept")
    public R<OrderActionResult> accept(@PathVariable String orderNo) {
        return R.ok(service.accept(orderNo));
    }

    @SaCheckPermission("repair:order:close")
    @PostMapping("/orders/{orderNo}/complete")
    public R<OrderActionResult> complete(@PathVariable String orderNo, @RequestBody Completion body) {
        return R.ok(service.complete(orderNo, body));
    }

    @SaCheckPermission("repair:order:close")
    @PostMapping("/orders/{orderNo}/unrepairable")
    public R<OrderActionResult> unrepairable(@PathVariable String orderNo, @RequestBody Unrepairable body) {
        return R.ok(service.unrepairable(orderNo, body));
    }

    @SaCheckPermission("repair:overview:view")
    @GetMapping("/overview")
    public R<Overview> overview() {
        return R.ok(service.overview());
    }

    @ExceptionHandler(RepairException.class)
    R<Map<String, ?>> businessError(RepairException error) {
        R<Map<String, ?>> response = R.fail(error.code(), error.getMessage());
        response.setData(error.data());
        return response;
    }

    private static List<MultipartFile> photos(MultipartHttpServletRequest request) {
        if (request.getMultiFileMap().keySet().stream().anyMatch(name -> !"photo".equals(name))) {
            throw new RepairException(400, "上传字段必须为 photo");
        }
        return request.getFiles("photo");
    }

    private static ResponseEntity<byte[]> image(Photo photo) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.getContentType()))
            .contentLength(photo.getSizeBytes())
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .header("X-Content-Type-Options", "nosniff")
            .body(photo.getContent());
    }
}
