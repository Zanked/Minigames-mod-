package com.example.miniconsole.murder.core;

import com.example.miniconsole.bedwars.core.ChatPhrases;
import com.example.miniconsole.murder.core.MurderCore.Mode;
import com.example.miniconsole.murder.core.MurderCore.Outcome;
import com.example.miniconsole.murder.core.MurderCore.Role;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Тесты правил Murder Mystery. Вызываются из CoreTests (gradlew logicTests). */
public final class MurderTests {
    private static int passed, failed;

    private static void check(boolean c, String name) {
        if (c) passed++;
        else { failed++; System.out.println("FAIL murder: " + name); }
    }

    public static int run() {
        roles();
        outcomes();
        suspicion();
        phrases();
        difficulty();
        System.out.println("murder: passed " + passed + ", failed " + failed);
        return failed;
    }

    static void roles() {
        Random r = new Random(9);
        for (int n = 8; n <= 12; n++) {
            for (int t = 0; t < 200; t++) {
                List<Role> c = MurderCore.assign(n, Mode.CLASSIC, r);
                check(c.size() == n, "size " + n);
                check(count(c, Role.MURDERER) == 1 && count(c, Role.DETECTIVE) == 1, "classic 1+1");
                List<Role> d = MurderCore.assign(n, Mode.DOUBLE_UP, r);
                check(count(d, Role.MURDERER) == 2 && count(d, Role.DETECTIVE) == 2, "double up 2+2 n=" + n);
                List<Role> i = MurderCore.assign(n, Mode.INFECTION, r);
                check(count(i, Role.INFECTED) == 1 && count(i, Role.SURVIVOR) == n - 1, "infection");
            }
        }
        // роли действительно случайны: убийца бывает на разных местах
        boolean[] seen = new boolean[10];
        for (int t = 0; t < 300; t++) seen[MurderCore.assign(10, Mode.CLASSIC, r).indexOf(Role.MURDERER)] = true;
        boolean all = true;
        for (boolean b : seen) all &= b;
        check(all, "murderer position random");
        check(Role.MURDERER.killer() && Role.INFECTED.killer() && !Role.DETECTIVE.killer(), "killers");
        check(Role.INNOCENT.good() && Role.DETECTIVE.good() && Role.SURVIVOR.good() && !Role.MURDERER.good(), "good side");
    }

    static int count(List<Role> l, Role r) {
        int n = 0;
        for (Role x : l) if (x == r) n++;
        return n;
    }

    static void outcomes() {
        check(MurderCore.outcome(Mode.CLASSIC, 5, 1, false) == Outcome.NONE, "running");
        check(MurderCore.outcome(Mode.CLASSIC, 5, 0, false) == Outcome.INNOCENTS_WIN, "murderer dead");
        check(MurderCore.outcome(Mode.CLASSIC, 0, 1, false) == Outcome.MURDERERS_WIN, "all dead");
        check(MurderCore.outcome(Mode.CLASSIC, 1, 1, true) == Outcome.INNOCENTS_WIN, "time up");
        check(MurderCore.outcome(Mode.DOUBLE_UP, 3, 1, false) == Outcome.NONE, "double one murderer left");
        check(MurderCore.outcome(Mode.INFECTION, 0, 9, false) == Outcome.INFECTED_WIN, "all infected");
        check(MurderCore.outcome(Mode.INFECTION, 1, 9, true) == Outcome.SURVIVORS_WIN, "survivor holds");
        check(MurderCore.outcome(Mode.INFECTION, 3, 0, false) == Outcome.NONE, "infected respawn, no win by killing them");
        check(Outcome.INNOCENTS_WIN.goodWon() && !Outcome.MURDERERS_WIN.goodWon(), "goodWon");
    }

    static void suspicion() {
        Suspicion s = new Suspicion();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        s.add(a, 0.4);
        s.add(a, 0.4);
        check(s.of(a) > 0.79 && s.of(a) <= 0.95, "accumulates, capped below certain");
        check(!s.isCertain(a), "not certain from hints");
        s.saw(b);
        check(s.isCertain(b) && s.of(b) == 1.0 && s.top().equals(b), "saw sword -> certain");
        s.decay(0.5);
        check(s.of(b) == 1.0 && s.of(a) < 0.5, "certain does not decay");
        s.clear(c);
        s.saw(c);
        check(!s.isCertain(c), "cleared stays cleared");
        s.forget(b);
        check(s.of(b) == 0, "forget");
    }

    static void phrases() {
        for (MurderPhrases.Topic t : MurderPhrases.Topic.values()) {
            List<ChatPhrases.Line> l = MurderPhrases.all(t);
            check(l != null && !l.isEmpty(), "phrases " + t);
            if (l == null) continue;
            for (ChatPhrases.Line line : l) {
                check(!line.ru().isBlank() && !line.en().isBlank() && line.ru().length() <= 40, "line " + line);
                boolean name = t == MurderPhrases.Topic.ACCUSE || t == MurderPhrases.Topic.SUSPECT;
                check(!name || (line.ru().contains("%s") && line.en().contains("%s")), "name slot " + line);
            }
        }
        List<String> names = List.of("Pixel_Kot", "Zefirka", "Ryzhik");
        check(MurderPhrases.accusation("zefirka убийца!!", names) == 1, "accuse ru");
        check(MurderPhrases.accusation("its ryzhik", names) == 2, "accuse en");
        check(MurderPhrases.accusation("pixel_kot has a sword", names) == 0, "accuse sword");
        check(MurderPhrases.accusation("привет zefirka", names) == -1, "no accusation");
    }

    static void difficulty() {
        check(MurderDifficulty.HARD.inFov(Math.cos(Math.toRadians(70))), "hard sees wide");
        check(!MurderDifficulty.EASY.inFov(Math.cos(Math.toRadians(70))), "easy narrower");
        check(MurderDifficulty.EASY.shootConfidence < MurderDifficulty.HARD.shootConfidence, "easy shoots on less evidence");
    }
}
