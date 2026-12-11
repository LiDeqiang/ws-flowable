package com.company.wsflowable.api.admin;

import com.company.wsflowable.application.EventReplayService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 事件人工重放端点（FR-012）。重放只重置投递状态，事件记录永不物理删除。
 */
@RestController
@RequestMapping("/admin/events")
public class EventAdminController {

    private final EventReplayService eventReplayService;

    public EventAdminController(EventReplayService eventReplayService) {
        this.eventReplayService = eventReplayService;
    }

    /**
     * 将失败事件重新置为待投递，由下个调度周期发送。
     *
     * @param eventId 事件 id
     */
    @PostMapping("/{eventId}/replay")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void replay(@PathVariable String eventId) {
        eventReplayService.replay(eventId);
    }
}
