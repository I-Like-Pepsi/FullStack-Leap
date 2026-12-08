package org.dromara.repair.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Param;
import org.dromara.repair.domain.RepairRows.*;

import java.time.LocalDateTime;
import java.util.List;

import static org.dromara.common.mybatis.interceptor.SqlLogInterceptor.LOG_PARAMETERS;

@InterceptorIgnore(others = LOG_PARAMETERS + "@true")
public interface RepairMapper {

    Draft draft(@Param("id") long id, @Param("owner") long owner, @Param("lock") boolean lock);

    Draft draftByKey(@Param("owner") long owner, @Param("key") String key);

    List<Draft> drafts(@Param("owner") long owner, @Param("offset") long offset, @Param("limit") int limit);

    long countDrafts(long owner);

    int insertDraft(Draft draft);

    int updateDraft(Draft draft);

    int finalizeDraft(@Param("id") long id, @Param("state") String state, @Param("time") LocalDateTime time);

    Order orderByKey(@Param("owner") long owner, @Param("key") String key);

    Order orderByDraft(long draftId);

    Order order(@Param("number") String number, @Param("owner") Long owner);

    List<Order> orders(@Param("filter") OrderFilter filter,
                       @Param("offset") long offset, @Param("limit") int limit);

    long countOrders(@Param("filter") OrderFilter filter);

    int insertOrder(Order order);

    int accept(@Param("number") String number, @Param("actor") long actor, @Param("name") String name,
               @Param("time") LocalDateTime time);

    int close(@Param("number") String number, @Param("actor") long actor, @Param("status") String status,
              @Param("result") String result, @Param("note") String note, @Param("reason") String reason,
              @Param("time") LocalDateTime time);

    List<Event> events(long orderId);

    int insertEvent(Event event);

    Photo photo(@Param("draftId") Long draftId, @Param("orderId") Long orderId, @Param("bytes") boolean bytes);

    int insertPhoto(@Param("id") long id, @Param("draftId") Long draftId, @Param("orderId") Long orderId,
                    @Param("photo") Photo photo, @Param("time") LocalDateTime time);

    int removeDraftPhoto(long draftId);

    int transferDraftPhoto(@Param("draftId") long draftId, @Param("orderId") long orderId);

    Counts overview(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
