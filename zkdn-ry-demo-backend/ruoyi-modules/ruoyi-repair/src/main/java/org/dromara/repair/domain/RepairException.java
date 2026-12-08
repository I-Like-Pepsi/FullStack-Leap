package org.dromara.repair.domain;

import java.util.Map;

public final class RepairException extends RuntimeException {

    private final int code;
    private final Map<String, ?> data;

    public RepairException(int code, String message) {
        this(code, message, null);
    }

    public RepairException(int code, String message, Map<String, ?> data) {
        super(message);
        this.code = code;
        this.data = data;
    }

    public int code() {
        return code;
    }

    public Map<String, ?> data() {
        return data;
    }
}
