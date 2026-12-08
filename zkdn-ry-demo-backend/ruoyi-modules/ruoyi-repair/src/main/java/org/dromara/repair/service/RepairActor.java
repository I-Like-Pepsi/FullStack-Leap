package org.dromara.repair.service;

import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.repair.domain.RepairException;
import org.dromara.system.api.domain.RoleDTO;
import org.dromara.system.api.model.LoginUser;

import java.util.List;

record RepairActor(long id, String name, boolean operator) {

    private static final String REPORTER_ROLE = "repair_reporter";
    private static final String OPERATOR_ROLE = "repair_operator";

    static RepairActor current() {
        LoginUser user = LoginHelper.getLoginUser();
        if (user == null || user.getUserId() == null) {
            throw new RepairException(401, "请先登录");
        }
        List<String> roles = user.getRoles() == null ? List.of() : user.getRoles().stream().map(RoleDTO::getRoleKey).toList();
        boolean reporter = roles.contains(REPORTER_ROLE);
        boolean operator = roles.contains(OPERATOR_ROLE);
        if (reporter == operator) {
            throw forbidden();
        }
        String name = user.getNickname();
        return new RepairActor(user.getUserId(), name == null || name.isBlank() ? user.getUsername() : name, operator);
    }

    static RepairActor reporter() {
        RepairActor actor = current();
        if (actor.operator()) {
            throw forbidden();
        }
        return actor;
    }

    static RepairActor operations() {
        RepairActor actor = current();
        if (!actor.operator()) {
            throw forbidden();
        }
        return actor;
    }

    Long ownerFilter() {
        return operator ? null : id;
    }

    static RepairException forbidden() {
        return new RepairException(403, "没有权限执行此操作");
    }
}
