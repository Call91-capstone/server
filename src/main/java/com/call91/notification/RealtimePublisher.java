package com.call91.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * WebSocket 실시간 알림 퍼블리셔
 * - 호출 상태 변경 푸시
 * - 출동 상태 변경 푸시
 */
@Service
public class RealtimePublisher {

    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * 호출 상태 변경 푸시
     *
     * @param dispatchId 출동 ID
     * @param payload 메시지 내용
     */
    public void publishCallStatusChange(Long dispatchId, Object payload) {
        String destination = "/topic/dispatches/" + dispatchId;

        try {
            messagingTemplate.convertAndSend(destination, payload);
            log.debug("Call status published: dispatchId={}, destination={}",
                    dispatchId, destination);
        } catch (Exception e) {
            log.error("Failed to publish call status: dispatchId={}, error={}",
                    dispatchId, e.getMessage());
        }
    }

    /**
     * 출동 상태 변경 푸시
     *
     * @param dispatchId 출동 ID
     * @param payload 메시지 내용
     */
    public void publishDispatchStatusChange(Long dispatchId, Object payload) {
        String destination = "/topic/dispatches/" + dispatchId;

        try {
            messagingTemplate.convertAndSend(destination, payload);
            log.debug("Dispatch status published: dispatchId={}, destination={}",
                    dispatchId, destination);
        } catch (Exception e) {
            log.error("Failed to publish dispatch status: dispatchId={}, error={}",
                    dispatchId, e.getMessage());
        }
    }

    /**
     * 범용 메시지 푸시
     *
     * @param destination 목적지 (예: /topic/dispatches/123)
     * @param payload 메시지 내용
     */
    public void publish(String destination, Object payload) {
        try {
            messagingTemplate.convertAndSend(destination, payload);
            log.debug("Message published: destination={}", destination);
        } catch (Exception e) {
            log.error("Failed to publish message: destination={}, error={}",
                    destination, e.getMessage());
        }
    }
}
