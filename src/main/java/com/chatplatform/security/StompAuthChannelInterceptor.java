package com.chatplatform.security;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    public StompAuthChannelInterceptor(JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        if (accessor.getCommand() == StompCommand.CONNECT) {
            authenticateConnect(accessor);
        } else if (accessor.getSessionAttributes() != null) {
            Object principal = accessor.getSessionAttributes().get("wsUser");
            if (principal instanceof StompPrincipal stompPrincipal && accessor.getUser() == null) {
                accessor.setUser(stompPrincipal);
            }
        }
        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String token = firstNativeHeader(accessor, "Authorization");
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        if (token == null) {
            token = accessor.getFirstNativeHeader("token");
        }
        if (token == null || !jwtService.isValid(token)) {
            throw new IllegalArgumentException("Invalid or missing WebSocket token");
        }

        String email = jwtService.extractEmail(token);
        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        UserPrincipal principal = (UserPrincipal) userDetails;
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
        StompPrincipal stompPrincipal = new StompPrincipal(principal.getId(), principal.getUsername());
        accessor.setUser(stompPrincipal);
        accessor.setHeader("simpUser", authentication);
        if (accessor.getSessionAttributes() != null) {
            accessor.getSessionAttributes().put("wsUser", stompPrincipal);
        }
    }

    private String firstNativeHeader(StompHeaderAccessor accessor, String name) {
        List<String> values = accessor.getNativeHeader(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }

    public record StompPrincipal(Long userId, String email) implements Principal {
        @Override
        public String getName() {
            return String.valueOf(userId);
        }
    }
}
