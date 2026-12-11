---
name: no-double-click
description: CoffeeBench UI에서 더블클릭 동작을 쓰지 않는다 (사용자가 UX가 나쁘다고 판단)
metadata:
  node_type: memory
  type: feedback
  modified: 2026-12-10T12:39:57.893Z
---

UI 조작에 더블클릭을 쓰지 않는다. 대신 버튼, 드래그, Ctrl/Shift+클릭, 목록 클릭, Enter 같은 명시적 조작을 쓴다.

**Why:** 2단계 결정 중 사용자가 "더블클릭 동작은 UX가 나쁘므로 사용 안 함"이라고 명시 (2026-12-10). 라이브러리 부품 배치는 드래그 + 추가 버튼, 묶음 안 부품 선택은 Ctrl+클릭 + 배치 목록으로 정함.
**How to apply:** 새 UI 조작을 설계하거나 선택지를 제안할 때 더블클릭을 선택지에 넣지 않는다. 관련: [[decision-workflow]]
