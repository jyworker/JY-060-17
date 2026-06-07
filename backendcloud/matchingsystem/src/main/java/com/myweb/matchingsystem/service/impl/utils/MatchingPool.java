package com.myweb.matchingsystem.service.impl.utils;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class MatchingPool extends Thread{

    private static final ReentrantLock lock = new ReentrantLock();
    private static final List<Player> players = new ArrayList<>();

    private static RestTemplate restTemplate;
    private static final String startGameUrl = "http://127.0.0.1:4000/api/pkmatch/start/game/";

    private static final long MATCH_INTERVAL_MS = 1000;
    private static final int RATING_PER_SECOND = 10;

    @Autowired
    public void setRestTemplate(RestTemplate restTemplate) {
        MatchingPool.restTemplate = restTemplate;
    }

    public void addPlayer(Integer userId, Integer rating, String difficulty) {
        lock.lock();
        try {
            players.add(new Player(userId, rating, 0, difficulty));
        } finally {
            lock.unlock();
        }
    }

    public void removePlayer(Integer userId) {
        lock.lock();
        try {
            Iterator<Player> iterator = players.iterator();
            while (iterator.hasNext()) {
                Player player = iterator.next();
                if (player.getUserId().equals(userId)) {
                    iterator.remove();
                }
            }
        } finally {
            lock.unlock();
        }
    }

    private void increaseWaitingTime() {
        for (Player player : players) {
            player.setWaitingTime(player.getWaitingTime() + 1);
        }
    }

    private boolean checkMatch(Player a, Player b) {
        int ratingDiff = Math.abs(a.getRating() - b.getRating());
        int allowedRatingDiff = Math.max(a.getWaitingTime(), b.getWaitingTime()) * RATING_PER_SECOND;
        return allowedRatingDiff >= ratingDiff && a.getDifficulty().equals(b.getDifficulty());
    }

    private void sendResult(Player a, Player b) {
        MultiValueMap<String, String> data = new LinkedMultiValueMap<>();
        data.add("a_id", a.getUserId().toString());
        data.add("b_id", b.getUserId().toString());
        data.add("difficulty", a.getDifficulty());
        restTemplate.postForEntity(startGameUrl, data, String.class);
    }

    private void matchPlayers() {
        List<Player> currentPlayers = new ArrayList<>(players);
        boolean[] used = new boolean[currentPlayers.size()];
        List<Player> matched = new ArrayList<>();

        for (int i = 0; i < currentPlayers.size(); i++) {
            if (used[i]) continue;
            for (int j = i + 1; j < currentPlayers.size(); j++) {
                if (used[j]) continue;
                Player a = currentPlayers.get(i);
                Player b = currentPlayers.get(j);
                if (a.getUserId().equals(b.getUserId())) {
                    used[j] = true;
                    continue;
                }
                if (checkMatch(a, b)) {
                    used[i] = true;
                    used[j] = true;
                    matched.add(a);
                    matched.add(b);
                    sendResult(a, b);
                    break;
                }
            }
        }

        for (Player p : matched) {
            players.remove(p);
        }
    }

    @Override
    public void run() {
        while(true) {
            try {
                Thread.sleep(MATCH_INTERVAL_MS);
                lock.lock();
                try {
                    increaseWaitingTime();
                    matchPlayers();
                } finally {
                    lock.unlock();
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    static List<Player> getPlayersForTest() {
        lock.lock();
        try {
            return new ArrayList<>(players);
        } finally {
            lock.unlock();
        }
    }

    static void clearPlayersForTest() {
        lock.lock();
        try {
            players.clear();
        } finally {
            lock.unlock();
        }
    }

    boolean checkMatchForTest(Player a, Player b) {
        return checkMatch(a, b);
    }

    void increaseWaitingTimeForTest() {
        lock.lock();
        try {
            increaseWaitingTime();
        } finally {
            lock.unlock();
        }
    }
}
