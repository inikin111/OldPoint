local result = ViewpointInteract.harvest({}, lower)
check(#result.labels == 2 and result.labels[1] == "Lower: Use" and result.labels[2] == "Upper: Use",
      "Same-square actions must retain their localized object names")
check(result.tips[2] == upper and result.seen == 2, "Native tooltips/requirements must be retained")
local combinedTarget = ViewpointInteract.target
ViewpointInteract.run({}, 2, "north")
check(executed == upper and executedSide == "north", "Upper action ran against the wrong object")
check(ViewpointInteract.target == combinedTarget, "Action target was not restored")
ViewpointInteract.run({}, 1, "west")
check(executed == lower, "Lower action ran against the wrong object")
runBroken = true
local ok = pcall(ViewpointInteract.run, {}, 2, nil)
check(not ok and ViewpointInteract.target == combinedTarget, "Failed action leaked its target")
runBroken = false
local saved = ViewpointInteract.actions
broken = true
result = ViewpointInteract.harvest({}, lower)
check(result.why and ViewpointInteract.actions == saved and ViewpointInteract.target == combinedTarget,
      "Partial collection must not leave stale or misindexed actions")
broken = false
active = false
nativeCalls = 0
result = ViewpointInteract.harvest({}, upper)
check(nativeCalls == 1 and result.labels[1] == "Use", "Non-controller mode must retain native single-object behavior")
