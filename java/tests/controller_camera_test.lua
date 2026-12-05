local menu = ISJoystickButtonRadialMenu
menu.onJoypadDown(Joypad.LStickButton, pad)
assert(not player.auto, 'native hold pauses auto-walk')
menu.onRepeatLeftStickButton(pad)
assert(not active, 'short click must not open the panel')
time = time + 300
menu.onRepeatLeftStickButton(pad)
assert(active and focus and not buttons, 'hold captures controls')
local p = focus
p:prerender()
tick()
assert(samples == 1)
menu.onRepeatLeftStickButton(pad)
assert(focus == p, 'repeat must not reopen')
p:onJoypadDown(Joypad.XButton, pad)
assert(player.sneak, 'native crouch action')
p:onJoypadDown(Joypad.YButton, pad)
assert(not player.auto, 'auto-walk disabled until release')
menu.onJoypadButtonReleased(Joypad.LStickButton, pad)
assert(not active and focus == nil and buttons and not player.auto)
assert(not p.shown)

menu.onJoypadDown(Joypad.LStickButton, pad)
time = time + 300
menu.onRepeatLeftStickButton(pad)
focus:onJoypadDown(Joypad.YButton, pad)
assert(not player.auto, 'queued auto-walk stays paused while held')
held = false
tick() -- release watchdog before dispatcher
assert(player.auto and not active and buttons, 'restore chosen auto-walk state')
menu.onJoypadButtonReleased(Joypad.LStickButton, pad)
assert(player.auto, 'double release must not toggle')

held = true
menu.onJoypadDown(Joypad.LStickButton, pad)
time = time + 300
menu.onRepeatLeftStickButton(pad)
focus:onJoypadDown(Joypad.BButton, pad)
assert(player.sit)
menu.onJoypadButtonReleased(Joypad.LStickButton, pad)
assert(not player.auto, 'sitting cancels auto-walk through native callback')

menu.onJoypadDown(Joypad.LStickButton, pad)
time = time + 300
menu.onRepeatLeftStickButton(pad)
local otherUI = {}
focus = otherUI
tick()
assert(not active and focus == otherUI and not buttons, 'do not steal new UI focus')
focus = nil
overhead = false
menu.displayLeft(pad)
assert(nativeDisplays == 1, 'other camera modes use native radial')
overhead = true
menu.onJoypadDown(Joypad.LStickButton, pad)
time = time + 300
menu.onRepeatLeftStickButton(pad)
assert(active)
connected = false
tick()
assert(not active and focus == nil, 'disconnect releases control ownership')
