package com.foodhub.userservice.service;

import com.foodhub.userservice.dto.role.RoleResponse;
import com.foodhub.userservice.entity.Role;
import com.foodhub.userservice.entity.RoleName;
import com.foodhub.userservice.exception.ResourceNotFoundException;
import com.foodhub.userservice.repository.RoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class RoleService {

    private final RoleRepository roleRepository;
    private final UserMapper userMapper;

    public RoleService(RoleRepository roleRepository, UserMapper userMapper) {
        this.roleRepository = roleRepository;
        this.userMapper = userMapper;
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> getAllRoles() {
        return roleRepository.findAll().stream()
                .map(userMapper::toRoleResponse)
                .toList();
    }

    @Transactional
    public Role getOrCreateRole(RoleName roleName) {
        return roleRepository.findByName(roleName.name())
                .orElseGet(() -> {
                    Role role = new Role();
                    role.setName(roleName.name());
                    role.setDescription(roleName.getDescription());
                    return roleRepository.save(role);
                });
    }

    @Transactional(readOnly = true)
    public Role getRequiredRole(RoleName roleName) {
        return roleRepository.findByName(roleName.name())
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleName.name()));
    }
}
