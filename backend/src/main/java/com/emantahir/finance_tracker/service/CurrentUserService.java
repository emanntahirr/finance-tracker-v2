package com.emantahir.finance_tracker.service;

import org.springframework.stereotype.Service;

import com.emantahir.finance_tracker.exception.NotFoundException;
import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.User;
import com.emantahir.finance_tracker.repository.PortfolioRepository;
import com.emantahir.finance_tracker.repository.UserRepository;
import com.emantahir.finance_tracker.util.SecurityUtil;

/**
 * one place to look up the logged in user and their portfolio
 * so each service doesnt repeat the same lookup
 */
@Service
public class CurrentUserService {

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final SecurityUtil securityUtil;

    public CurrentUserService(UserRepository userRepository,
        PortfolioRepository portfolioRepository,
        SecurityUtil securityUtil)
    {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.securityUtil = securityUtil;
    }

    public String getUsername() {
        return securityUtil.getCurrentUserUsername();
    }

    public User getUser() {
        String username = getUsername();
        return userRepository.findByUsernameIgnoreCase(username)
            .orElseThrow(() -> new NotFoundException("User not found: " + username));
    }

    public Portfolio getPortfolio() {
        User user = getUser();
        return portfolioRepository.findByUser(user)
            .orElseThrow(() -> new NotFoundException("Portfolio not found for user: " + user.getUsername()));
    }
}
