package com.sky.service.impl;

import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.exception.LoginFailedException;
import com.sky.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserMapper userMapper;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void wxLogin_existingMockUser_returnsUser() {
        User existing = User.builder().id(1L).openid("mock_demo").name("demo").build();
        when(userMapper.getByOpenId("mock_demo")).thenReturn(existing);
        UserLoginDTO dto = new UserLoginDTO();
        dto.setCode("demo");

        User user = userService.wxLogin(dto);

        assertThat(user.getId()).isEqualTo(1L);
        verify(userMapper, never()).insert(any());
    }

    @Test
    void wxLogin_newCode_autoRegistersMockOpenid() {
        when(userMapper.getByOpenId("mock_newuser")).thenReturn(null);
        UserLoginDTO dto = new UserLoginDTO();
        dto.setCode("newuser");

        User user = userService.wxLogin(dto);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        assertThat(captor.getValue().getOpenid()).isEqualTo("mock_newuser");
        assertThat(captor.getValue().getName()).isEqualTo("newuser");
        assertThat(captor.getValue().getCreateTime()).isNotNull();
        assertThat(user.getOpenid()).isEqualTo("mock_newuser");
    }

    @Test
    void wxLogin_blankCode_throwsLoginFailed() {
        UserLoginDTO dto = new UserLoginDTO();
        dto.setCode("  ");

        assertThatThrownBy(() -> userService.wxLogin(dto))
                .isInstanceOf(LoginFailedException.class);
        verify(userMapper, never()).getByOpenId(any());
    }
}
