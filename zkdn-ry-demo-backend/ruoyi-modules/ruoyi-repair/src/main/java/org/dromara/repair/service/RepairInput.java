package org.dromara.repair.service;

import org.dromara.repair.domain.RepairApi.DeviceType;
import org.dromara.repair.domain.RepairApi.Form;
import org.dromara.repair.domain.RepairApi.PhotoAction;
import org.dromara.repair.domain.RepairApi.Status;
import org.dromara.repair.domain.RepairException;
import org.dromara.repair.domain.RepairRows.FormFields;
import org.dromara.repair.domain.RepairRows.OrderFilter;
import org.dromara.repair.domain.RepairRows.Photo;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class RepairInput {

    static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024;
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private RepairInput() {
    }

    static String key(String input) {
        if (input == null || !input.matches("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            throw invalid("请求键必须是 UUID");
        }
        return UUID.fromString(input).toString();
    }

    static long id(String input) {
        if (input == null || !input.matches("[1-9][0-9]{0,18}")) {
            throw invalid("草稿 ID 无效");
        }
        try {
            return Long.parseLong(input);
        } catch (NumberFormatException e) {
            throw invalid("草稿 ID 无效");
        }
    }

    static String orderNo(String input) {
        if (!input.matches("BX-[1-9][0-9]{0,18}")) {
            throw invalid("报修单号格式无效");
        }
        return input;
    }

    static int version(String input) {
        return positiveInt(input, "草稿版本无效");
    }

    static Page page(String pageNum, String pageSize) {
        int number = pageNum == null ? 1 : positiveInt(pageNum, "页码无效");
        int size = pageSize == null ? 20 : positiveInt(pageSize, "每页条数无效");
        if (size > 100) {
            throw invalid("每页条数最多为 100");
        }
        return new Page((number - 1L) * size, size);
    }

    private static int positiveInt(String input, String message) {
        if (input == null || !input.matches("[1-9][0-9]{0,9}")) {
            throw invalid(message);
        }
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException e) {
            throw invalid(message);
        }
    }

    static <T extends Enum<T>> T enumValue(Class<T> type, String input, String message) {
        try {
            return Enum.valueOf(type, input);
        } catch (IllegalArgumentException e) {
            throw invalid(message);
        }
    }

    static OrderFilter orderFilter(Long owner, String deviceType, String status, String reporterName,
                                   String submittedFrom, String submittedTo, String sort) {
        String device = deviceType == null ? null : enumValue(DeviceType.class, deviceType, "设备类型无效").name();
        String state = status == null ? null : enumValue(Status.class, status, "工单状态无效").name();
        String name = clean(reporterName);
        if (name != null && name.codePointCount(0, name.length()) > 30) {
            throw invalid("报修人姓名最多 30 字");
        }
        if (sort != null && !"asc".equals(sort) && !"desc".equals(sort)) {
            throw invalid("提交时间排序方向无效");
        }
        LocalDate first = filterDate(submittedFrom);
        LocalDate last = filterDate(submittedTo);
        if ((first == null) != (last == null)) {
            throw invalid("请选择完整的提交日期范围");
        }
        if (first != null && last != null && first.isAfter(last)) {
            throw invalid("开始日期不能晚于结束日期");
        }
        LocalDateTime from = first == null ? null : businessMidnightUtc(first);
        LocalDateTime to = last == null ? null : businessMidnightUtc(last.plusDays(1));
        return new OrderFilter(owner, device, state, name, from, to, "asc".equals(sort));
    }

    private static LocalDate filterDate(String value) {
        if (value == null) {
            return null;
        }
        if (!value.matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}")) {
            throw invalid("提交日期格式应为 YYYY-MM-DD");
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw invalid("提交日期无效");
        }
    }

    static LocalDateTime businessMidnightUtc(LocalDate date) {
        return LocalDateTime.ofInstant(date.atStartOfDay(BUSINESS_ZONE).toInstant(), ZoneOffset.UTC);
    }

    static FormFields fields(Form form, boolean required) {
        Map<String, String> errors = new LinkedHashMap<>();
        FormFields fields = new FormFields();
        String type = clean(form.getDeviceType());
        if (type == null && required) {
            errors.put("deviceType", "请选择设备类型");
        } else if (type != null) {
            try {
                DeviceType.valueOf(type);
            } catch (IllegalArgumentException e) {
                errors.put("deviceType", "请选择有效的设备类型");
            }
        }
        fields.setDeviceType(type);
        fields.setDeviceLocation(field(errors, "deviceLocation", "故障部位", form.getDeviceLocation(), 100, required));
        fields.setFaultDescription(field(errors, "faultDescription", "故障描述", form.getFaultDescription(), 500, required));
        String phone = field(errors, "contactPhone", "联系电话", form.getContactPhone(), 30, required);
        if (required && form.getContactPhone() != null && form.getContactPhone().length() > 30) {
            errors.put("contactPhone", "联系电话最多 30 字");
        }
        if (required && phone != null && !errors.containsKey("contactPhone")
            && (!phone.matches("[0-9 +()\\-]+") || !phone.replaceAll("[^0-9]", "").matches("[0-9]{6,20}"))) {
            errors.put("contactPhone", "请输入含 6–20 位数字的手机或座机号码");
        }
        fields.setContactPhone(phone);
        checkFields(errors);
        return fields;
    }

    static String field(Map<String, String> errors, String key, String label, String input, int limit, boolean required) {
        String value = clean(input);
        if (value == null && required) {
            errors.put(key, "请填写" + label);
        } else if (value != null && value.codePointCount(0, value.length()) > limit) {
            errors.put(key, label + "最多 " + limit + " 字");
        }
        return value;
    }

    static void checkFields(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            throw new RepairException(40001, "请检查表单内容", Map.of("fieldErrors", errors));
        }
    }

    static void nonEmptyDraft(FormFields fields, boolean hasPhoto) {
        if (!hasPhoto && fields.getDeviceType() == null && fields.getDeviceLocation() == null
            && fields.getFaultDescription() == null && fields.getContactPhone() == null) {
            checkFields(Map.of("form", "请填写至少一项内容或添加现场照片"));
        }
    }

    static Upload upload(String action, List<MultipartFile> files) {
        PhotoAction mode = action == null ? PhotoAction.KEEP : enumValue(PhotoAction.class, action, "照片操作无效");
        if (mode != PhotoAction.REPLACE) {
            if (!files.isEmpty()) {
                throw invalid("只有替换照片时可以上传文件");
            }
            return new Upload(mode, null);
        }
        if (files.size() != 1 || files.getFirst().isEmpty()) {
            throw invalid("请选择一张非空的现场照片");
        }
        MultipartFile file = files.getFirst();
        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new RepairException(413, "现场照片不能超过 5 MiB");
        }
        try {
            byte[] bytes = file.getBytes();
            Photo photo = new Photo();
            photo.setContentType(imageType(bytes));
            photo.setSizeBytes(bytes.length);
            photo.setContent(bytes);
            photo.setOriginalFilename(photoFilename(file.getOriginalFilename()));
            return new Upload(mode, photo);
        } catch (IOException e) {
            throw new RepairException(415, "请选择可读取的 JPEG 或 PNG 图片");
        }
    }

    private static String imageType(byte[] bytes) throws IOException {
        boolean jpeg = bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8
            && (bytes[2] & 0xff) == 0xff;
        boolean png = bytes.length >= 8 && ByteBuffer.wrap(bytes).getLong() == 0x89504e470d0a1a0aL;
        if (jpeg || png) {
            // 读取图片头和尺寸即可识别文件，避免将大尺寸压缩图片展开成像素缓冲区。
            try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(stream);
                if (readers.hasNext()) {
                    ImageReader reader = readers.next();
                    try {
                        String type = jpeg ? "JPEG" : "PNG";
                        reader.setInput(stream, true, true);
                        if (type.equalsIgnoreCase(reader.getFormatName()) && reader.getWidth(0) > 0 && reader.getHeight(0) > 0) {
                            return "image/" + (jpeg ? "jpeg" : "png");
                        }
                    } finally {
                        reader.dispose();
                    }
                }
            }
        }
        throw new RepairException(415, "现场照片仅支持 JPEG 或 PNG");
    }

    private static String photoFilename(String filename) {
        if (filename == null) {
            return null;
        }
        // 文件名只供界面展示，丢弃客户端传入的路径和控制字符。
        int separator = Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\'));
        String basename = filename.substring(separator + 1).replaceAll("[\\p{Cc}\\p{Cf}]", "").strip();
        if (basename.isEmpty() || basename.equals(".") || basename.equals("..")) {
            return null;
        }
        int length = Math.min(basename.codePointCount(0, basename.length()), 255);
        return basename.substring(0, basename.offsetByCodePoints(0, length));
    }

    static String hash(FormFields fields, Photo photo) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(fields.getDeviceType(), fields.getDeviceLocation(), fields.getFaultDescription(),
                fields.getContactPhone())) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            if (photo != null) {
                digest.update(photo.getContent());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("缺少 SHA-256 算法", e);
        }
    }

    static void copy(FormFields source, FormFields target) {
        target.setDeviceType(source.getDeviceType());
        target.setDeviceLocation(source.getDeviceLocation());
        target.setFaultDescription(source.getFaultDescription());
        target.setContactPhone(source.getContactPhone());
    }

    static RepairException invalid(String message) {
        return new RepairException(400, message);
    }

    private static String clean(String input) {
        if (input == null) {
            return null;
        }
        String value = input.strip();
        return value.isEmpty() ? null : value;
    }

    record Upload(PhotoAction action, Photo photo) {
    }

    record Page(long offset, int limit) {
    }
}
