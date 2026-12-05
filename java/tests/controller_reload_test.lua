local prompt = ISButtonPrompt
assert(Joypad.Texture.LBumper:getTexture() == "media/ui/OldPointPad/L.png")
assert(Joypad.Texture.RBumper:getTexture() == "media/ui/OldPointPad/R.png")
assert(Joypad.Texture.LTrigger:getTexture() == "media/ui/OldPointPad/ZL.png")
assert(Joypad.Texture.RTrigger:getTexture() == "media/ui/OldPointPad/ZR.png")
prompt.player = 0
local function gesture(duration)
    prompt:onRBPress()
    time = time + duration
    prompt:onJoypadButtonReleased(Joypad.RBumper, pad)
end
gesture(120)
gesture(499)
gesture(500)
gesture(900)
assert(reloads == 2 and nativePresses == 0 and nativeReleases == 0)
prompt:onRBPress()
focus = {}
prompt:onJoypadButtonReleased(Joypad.RBumper, pad)
assert(reloads == 2)
focus = nil
overhead = false
assert(Joypad.Texture.RBumper:getTexture() == "vanilla")
gesture(120)
assert(reloads == 2 and nativePresses == 1 and nativeReleases == 1)
