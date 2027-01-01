who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
local board = {}
function Tick()
  local number = ticks % 33
  if number < 10 then
    local b = board[number]
    for row = 0, 11 do
      for column = 0, 9 do
        local cell = MultiboardGetItem(b, row, column)
        MultiboardSetItemValue(cell, '|cffffcc00' .. (ticks // 33 + number) * (row + 1) * column % 997 .. '|r')
        MultiboardSetItemValueColor(cell, 255, 200 - column, 100 + row, 255)
        MultiboardSetItemWidth(cell, 0.03 + 0.01 * column)
        MultiboardSetItemStyle(cell, true, column == 0)
        MultiboardReleaseItem(cell)
      end
    end
    MultiboardSetTitleText(b, 'Time ' .. ticks)
  end
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
for i = 0, 9 do
  board[i] = CreateMultiboard()
  MultiboardSetColumnCount(board[i], 10)
  MultiboardSetRowCount(board[i], 12)
  MultiboardDisplay(board[i], i == 0)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
