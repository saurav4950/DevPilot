package devPilot.backend.controllers;

import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import devPilot.backend.dto.ChatMessageRequest;
import devPilot.backend.dto.ChatMessageResponse;
import devPilot.backend.dto.ChatSessionResponse;
import devPilot.backend.dto.CreateChatSessionRequest;
import devPilot.backend.security.CurrentUser;
import devPilot.backend.services.ChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/chat")
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
@RequiredArgsConstructor
public class ChatController {

    private final CurrentUser currentUser;
    private final ChatService chatService;

    @PostMapping("/sessions")
    public ChatSessionResponse createSession(@Valid @RequestBody CreateChatSessionRequest request) {
        return chatService.createSession(currentUser.require().getId(), request);
    }

    @GetMapping("/sessions")
    public List<ChatSessionResponse> listSessions(@RequestParam UUID repositoryId) {
        return chatService.listSessions(currentUser.require().getId(), repositoryId);
    }

    @GetMapping("/sessions/{sessionId}")
    public List<ChatMessageResponse> getMessages(@PathVariable UUID sessionId) {
        return chatService.getMessages(currentUser.require().getId(), sessionId);
    }

    @PostMapping("/sessions/{sessionId}/messages/stream")
    public SseEmitter streamMessage(
            @PathVariable UUID sessionId,
            @Valid @RequestBody ChatMessageRequest request) {
        return chatService.streamReply(
                currentUser.require().getId(), sessionId, request.content());
    }
}
