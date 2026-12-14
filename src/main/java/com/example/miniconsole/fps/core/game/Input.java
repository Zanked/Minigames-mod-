package com.example.miniconsole.fps.core.game;

/** Управление на один тик: от игрока (клавиатура/мышь) или от бота — одинаковое. */
public final class Input {
    public float forward, strafe;      // -1..1
    public float yaw, pitch;           // желаемый взгляд (радианы)
    public boolean jump, crouch, sprint, fire, aim, reload, use, drop;
    public int selectSlot = -1;        // 0..4, -1 нет
    public boolean nextGrenade;
    public boolean firePressed;        // нажатие (для полуавтоматов)
    public boolean aimPressed;

    public void clear() {
        forward = strafe = 0;
        jump = crouch = sprint = fire = aim = reload = use = drop = false;
        selectSlot = -1;
        nextGrenade = false;
        firePressed = aimPressed = false;
    }
}
