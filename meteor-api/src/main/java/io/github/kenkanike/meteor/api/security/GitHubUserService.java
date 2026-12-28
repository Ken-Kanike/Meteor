package io.github.kenkanike.meteor.api.security;

import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

/**
 * Turns a GitHub sign-in into a Meteor user, creating the user on first sign-in.
 */
@Component
public class GitHubUserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> github;
    private final UserService users;

    @Autowired
    public GitHubUserService(UserService users) {
        this(new DefaultOAuth2UserService(), users);
    }

    GitHubUserService(OAuth2UserService<OAuth2UserRequest, OAuth2User> github, UserService users) {
        this.github = github;
        this.users = users;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User profile = github.loadUser(request);
        return toPrincipal(profile);
    }

    MeteorPrincipal toPrincipal(OAuth2User profile) {
        Object id = profile.getAttribute("id");
        String login = profile.getAttribute("login");
        if (!(id instanceof Number number) || login == null || login.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_profile"), "GitHub profile is incomplete");
        }
        AppUser user = users.signIn(number.longValue(), login, profile.getAttribute("name"));
        if (user.isSuspended()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("suspended"), "this account is suspended");
        }
        return new MeteorPrincipal(user.getId(), user.getLogin(), profile);
    }
}
