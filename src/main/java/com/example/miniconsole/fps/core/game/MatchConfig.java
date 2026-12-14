package com.example.miniconsole.fps.core.game;

import com.example.miniconsole.fps.core.anim.Species;

/** Настройки матча из лобби. */
public final class MatchConfig {
    public Mode mode = Mode.COMPETITIVE;
    public int roundsToWin = 9;        // соревновательный: до N побед (половина = N-1 раундов)
    public int killLimit = 50;         // командный бой (на команду)
    public int ffaLimit = 25;          // каждый сам за себя
    public int botsBlue = 4, botsRed = 5;
    public int difficulty = 1;         // 0..3
    public boolean humanPlays = true;
    public Team.Squad humanSquad = Team.Squad.BLUE;
    public boolean blueStartsAttack = true;
    public String humanName = "Player";
    public Species humanSpecies = Species.CAT;
    public int humanFur, humanAccessory;
    public boolean russian = true;
    public float timeScale = 1f;       // для симуляций
}
