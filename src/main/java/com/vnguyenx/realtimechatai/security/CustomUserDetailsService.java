package com.vnguyenx.realtimechatai.security;

import com.vnguyenx.realtimechatai.entity.User;
import com.vnguyenx.realtimechatai.repository.UserRepository;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Dùng cho đăng nhập (DaoAuthenticationProvider). KHÔNG kiểm tra khoá ở đây: việc đó
     *  do AuthService.login làm SAU khi đã xác thực mật khẩu, để không lộ trạng thái tài khoản. */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Không tìm thấy user: " + username));
        return toUserDetails(user);
    }

    /** Dùng cho JwtAuthFilter và WebSocket: chỉ trả về user còn hoạt động và không bị khoá.
     *  Rỗng nếu user không tồn tại, bị khoá hoặc không hoạt động. */
    public Optional<UserDetails> findActiveByUsername(String username) {
        return userRepository.findByUsername(username)
                .filter(u -> !Boolean.TRUE.equals(u.getIsBanned()) && !Boolean.FALSE.equals(u.getIsActive()))
                .map(this::toUserDetails);
    }

    private UserDetails toUserDetails(User user) {
        return org.springframework.security.core.userdetails.User.builder()
                .username(user.getUsername())
                .password(user.getPassword()) // đã hash sẵn trong DB
                .authorities(new SimpleGrantedAuthority("ROLE_" + user.getRole())) // ROLE_CUSTOMER / ROLE_ADMIN
                .build();
    }
}