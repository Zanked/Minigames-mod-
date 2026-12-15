package com.example.miniconsole.movers.client;

import com.example.miniconsole.diner.net.PartyLink;
import com.example.miniconsole.diner.net.PartyMsg;
import com.example.miniconsole.movers.BoomProgress;
import com.example.miniconsole.movers.BoomUi;
import com.example.miniconsole.movers.MAudio;
import com.example.miniconsole.movers.MSoft;
import com.example.miniconsole.movers.MysteryProgress;
import com.example.miniconsole.movers.MysteryUi;
import com.example.miniconsole.movers.MoverSounds;
import com.example.miniconsole.movers.RunProgress;
import com.example.miniconsole.movers.RunUi;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.Supplier;

/** «Лапки прочь!» и «Хлопушки»: прогресс в config/miniconsole, сеть — общие комнаты мода. */
final class Games {
    private Games() {
    }

    private static RunProgress RP;
    private static BoomProgress BP;
    private static MysteryProgress MP;

    private static Path dir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("miniconsole");
    }

    private static String key() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? mc.player.getUUID().toString() : "local";
    }

    static RunProgress run() {
        if (RP == null) {
            RP = RunProgress.load(dir(), key());
        }
        return RP;
    }

    static MysteryProgress mystery() {
        if (MP == null) {
            MP = MysteryProgress.load(dir(), key());
        }
        return MP;
    }

    static BoomProgress boom() {
        if (BP == null) {
            BP = BoomProgress.load(dir(), key());
        }
        return BP;
    }

    static final class Runner extends SoftGame {
        @Override
        protected MSoft make(MAudio audio, String playerName) {
            return new RunUi(run(), audio, PartyLink.client(PartyMsg.G_RUNNER));
        }

        @Override
        protected Map<String, ? extends Supplier<SoundEvent>> sounds() {
            return MoverSounds.RUNNER;
        }

        @Override
        protected boolean soundOn() {
            return run().sound;
        }

        @Override
        protected boolean musicOn() {
            return run().music;
        }

        @Override
        protected void onOpen() {
            run().installed = true;
            run().save();
        }

        @Override
        protected void save() {
            run().save();
        }

        @Override
        protected void addPlayMs(long ms) {
            run().playMs += ms;
        }

        @Override
        protected String slotName() {
            return "runner";
        }
    }

    static final class Boom extends SoftGame {
        @Override
        protected MSoft make(MAudio audio, String playerName) {
            return new BoomUi(boom(), audio, PartyLink.client(PartyMsg.G_BOOM), playerName);
        }

        @Override
        protected Map<String, ? extends Supplier<SoundEvent>> sounds() {
            return MoverSounds.BOOM;
        }

        @Override
        protected boolean soundOn() {
            return boom().sound;
        }

        @Override
        protected boolean musicOn() {
            return boom().music;
        }

        @Override
        protected void onOpen() {
            boom().installed = true;
            boom().save();
        }

        @Override
        protected void save() {
            boom().save();
        }

        @Override
        protected void addPlayMs(long ms) {
            boom().playMs += ms;
        }

        @Override
        protected String slotName() {
            return "boom";
        }
    }

    static final class Mystery extends SoftGame {
        @Override
        protected MSoft make(MAudio audio, String playerName) {
            return new MysteryUi(mystery(), audio, PartyLink.client(PartyMsg.G_MYSTERY), playerName);
        }

        @Override
        protected Map<String, ? extends Supplier<SoundEvent>> sounds() {
            return MoverSounds.MYSTERY;
        }

        @Override
        protected boolean soundOn() {
            return mystery().sound;
        }

        @Override
        protected boolean musicOn() {
            return mystery().music;
        }

        @Override
        protected void onOpen() {
            mystery().installed = true;
            mystery().save();
        }

        @Override
        protected void save() {
            mystery().save();
        }

        @Override
        protected void addPlayMs(long ms) {
            mystery().playMs += ms;
        }

        @Override
        protected String slotName() {
            return "mystery";
        }
    }
}
