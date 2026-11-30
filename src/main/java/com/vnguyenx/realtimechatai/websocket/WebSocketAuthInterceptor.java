package com.vnguyenx.realtimechatai.websocket;

import com.vnguyenx.realtimechatai.entity.User;
import com.vnguyenx.realtimechatai.repository.ConversationMemberRepository;
import com.vnguyenx.realtimechatai.repository.UserRepository;
import com.vnguyenx.realtimechatai.security.CustomUserDetailsService;
import com.vnguyenx.realtimechatai.security.JwtService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    // /topic/conversation.{id} (có thể kèm hậu tố sau dấu chấm)
    private static final Pattern CONVERSATION_TOPIC =
            Pattern.compile("^/topic/conversation\\.(\\d+)(\\..*)?$");

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final UserRepository userRepository;
    private final ConversationMemberRepository conversationMemberRepository;

    public WebSocketAuthInterceptor(JwtService jwtService,
                                    CustomUserDetailsService userDetailsService,
                                    UserRepository userRepository,
                                    ConversationMemberRepository conversationMemberRepository) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.userRepository = userRepository;
        this.conversationMemberRepository = conversationMemberRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        // ĐIỂM MẤU CHỐT: dùng getAccessor(), KHÔNG dùng wrap()
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticateOnConnect(message, accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeSubscribe(message, accessor);
        }
        return message;
    }

    /** CONNECT bắt buộc có token hợp lệ của user còn hoạt động; không thì từ chối (ERROR frame). */
    private void authenticateOnConnect(Message<?> message, StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw deny(message);
        }
        String token = header.substring(7);
        if (!jwtService.isTokenValid(token)) {
            throw deny(message);
        }
        String username = jwtService.extractUsername(token);
        UserDetails userDetails = userDetailsService.findActiveByUsername(username)
                .orElseThrow(() -> deny(message));

        accessor.setUser(new UsernamePasswordAuthenticationToken(username, null, userDetails.getAuthorities()));
        // BẮT BUỘC: giữ header "mutable" để thay đổi được giữ lại trong pipeline
        accessor.setLeaveMutable(true);
    }

    /** SUBSCRIBE /topic/conversation.{id}: chỉ thành viên của cuộc trò chuyện đó mới được nghe. */
    private void authorizeSubscribe(Message<?> message, StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal == null) {
            throw deny(message);
        }
        String destination = accessor.getDestination();
        if (destination == null) {
            return;
        }
        Matcher matcher = CONVERSATION_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            return; // topic khác (chưa có quy tắc riêng)
        }

        Long conversationId;
        try {
            conversationId = Long.valueOf(matcher.group(1));
        } catch (NumberFormatException e) {
            throw deny(message);
        }

        Long userId = userRepository.findByUsername(principal.getName())
                .map(User::getId)
                .orElse(null);
        if (userId == null
                || !conversationMemberRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw deny(message);
        }
    }

    private MessageDeliveryException deny(Message<?> message) {
        return new MessageDeliveryException(message, "Chưa đăng nhập hoặc không có quyền");
    }
}