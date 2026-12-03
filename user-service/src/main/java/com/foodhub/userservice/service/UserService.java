package com.foodhub.userservice.service;

import com.foodhub.userservice.exception.ApiException;
import org.springframework.http.HttpStatus;
import java.util.UUID;
import com.foodhub.userservice.dto.UserCreateRequest;
import com.foodhub.userservice.dto.UserResponse;
import com.foodhub.userservice.dto.UserUpdateRequest;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = new BCryptPasswordEncoder();
    }

    public UserResponse createUser(UserCreateRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already in use");
        }

        User user = new User();
        user.setEmail(request.getEmail());
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));

        User savedUser = userRepository.save(user);
        return UserService.toResponse(savedUser);
    }

    public UserResponse getUserById(String id) {
        User user = findUser(id);
        return UserService.toResponse(user);
    }

    public UserResponse getUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found with email: " + email));
        return UserService.toResponse(user);
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(UserService::toResponse)
                .collect(Collectors.toList());
    }

    public UserResponse updateUser(String id, UserUpdateRequest request) {
        User user = findUser(id);

        if (request.getFirstName() != null && !request.getFirstName().isEmpty()) {
            user.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null && !request.getLastName().isEmpty()) {
            user.setLastName(request.getLastName());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }

        User updated = userRepository.save(user);
        return UserService.toResponse(updated);
    }

    public void deleteUser(String id) {
        userRepository.delete(findUser(id));
    }

    private User findUser(String id) {
        ApiException notFound = new ApiException(HttpStatus.NOT_FOUND, "User not found with id: " + id);
        try {
            return userRepository.findById(UUID.fromString(id)).orElseThrow(() -> notFound);
        } catch (IllegalArgumentException e) {
            throw notFound;
        }
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId().toString(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
