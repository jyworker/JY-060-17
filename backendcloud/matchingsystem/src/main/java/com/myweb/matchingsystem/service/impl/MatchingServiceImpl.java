package com.myweb.matchingsystem.service.impl;

import com.myweb.matchingsystem.service.MatchingService;
import com.myweb.matchingsystem.service.impl.utils.MatchingPool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;

@Service
public class MatchingServiceImpl implements MatchingService {
    
    @Autowired
    private MatchingPool matchingPool;

    @PostConstruct
    public void init() {
        if (!matchingPool.isAlive()) {
            matchingPool.start();
        }
    }

    @Override
    public String addPlayer(Integer userId, Integer rating, String difficulty) {
        matchingPool.addPlayer(userId, rating, difficulty);
        return "add Player success";
    }

    @Override
    public String removePlayer(Integer userId) {
        matchingPool.removePlayer(userId);
        return "remove Player success";
    }
    
    public MatchingPool getMatchingPool() {
        return matchingPool;
    }
}
