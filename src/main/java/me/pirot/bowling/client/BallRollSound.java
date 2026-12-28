package me.pirot.bowling.client;

import me.pirot.bowling.entity.BowlingBallEntity;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Low rumble of a ball rolling down the boards; louder and higher the faster it goes. */
public class BallRollSound extends AbstractTickableSoundInstance {
    private final BowlingBallEntity ball;

    public BallRollSound(BowlingBallEntity ball) {
        super(SoundEvents.MINECART_RIDING, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.ball = ball;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.0f;
        this.x = ball.getX();
        this.y = ball.getY();
        this.z = ball.getZ();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (ball.isRemoved()) {
            stop();
            return;
        }
        x = ball.getX();
        y = ball.getY();
        z = ball.getZ();
        float speed = ball.clientSpeed();
        boolean grounded = Math.abs(ball.getDeltaMovement().y) < 0.05;
        volume = grounded ? Math.min(0.9f, speed / 9f) * 0.85f : 0f;
        pitch = 0.45f + Math.min(0.5f, speed * 0.045f);
    }
}
