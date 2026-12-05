package com.foodhub.apigateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "security.rbac")
public class RbacPolicyProperties {

    private List<RbacRule> rules = new ArrayList<>();

    public List<RbacRule> getRules() {
        return rules;
    }

    public void setRules(List<RbacRule> rules) {
        this.rules = rules;
    }

    public static class RbacRule {
        private String id;
        private List<String> methods = new ArrayList<>();
        private List<String> paths = new ArrayList<>();
        private boolean permitAll;
        private boolean denyAll;
        private List<String> roles = new ArrayList<>();

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public List<String> getMethods() {
            return methods;
        }

        public void setMethods(List<String> methods) {
            this.methods = methods;
        }

        public List<String> getPaths() {
            return paths;
        }

        public void setPaths(List<String> paths) {
            this.paths = paths;
        }

        public boolean isPermitAll() {
            return permitAll;
        }

        public void setPermitAll(boolean permitAll) {
            this.permitAll = permitAll;
        }

        public boolean isDenyAll() {
            return denyAll;
        }

        public void setDenyAll(boolean denyAll) {
            this.denyAll = denyAll;
        }

        public List<String> getRoles() {
            return roles;
        }

        public void setRoles(List<String> roles) {
            this.roles = roles;
        }
    }
}
