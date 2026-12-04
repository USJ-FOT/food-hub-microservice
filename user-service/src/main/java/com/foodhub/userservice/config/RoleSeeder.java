package com.foodhub.userservice.config;

import com.foodhub.userservice.entity.Role;
import com.foodhub.userservice.entity.RoleName;
import com.foodhub.userservice.repository.RoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RoleSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RoleSeeder.class);

    private final RoleRepository roleRepository;

    public RoleSeeder(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        for (RoleName roleName : RoleName.values()) {
            if (!roleRepository.existsByName(roleName.name())) {
                Role role = new Role();
                role.setName(roleName.name());
                role.setDescription(roleName.getDescription());
                roleRepository.save(role);
                log.info("Seeded default FoodHub role: {}", roleName.name());
            }
        }
    }
}
