#!/usr/bin/env python3
"""Linked Controller: one item model per held-button combination (6 buttons -> 63 'pressed' models), so the buttons
visibly press in while the controller is in use. Copies models/item/linked_controller/powered.json, moves the pressed
buttons down, and rewrites the override list of models/item/linked_controller.json (predicate create:buttons = mask/64).
Button bits follow LinkedControllerClient.controls(): forward, left, back, right, jump, sneak."""
import copy, json, os

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'create', 'models', 'item')
# bit -> element index in powered.json (the d-pad + two action buttons, matched by position)
BUTTON_ELEMENT = {0: 7, 1: 5, 2: 6, 3: 4, 4: 8, 5: 9}
PRESS = 0.8   # pixels


def save(obj, path):
    with open(path, 'w') as f:
        json.dump(obj, f, indent=1)
        f.write('\n')


def main():
    powered = json.load(open(os.path.join(ROOT, 'linked_controller', 'powered.json')))
    overrides = [{'predicate': {'create:active': 1}, 'model': 'create:item/linked_controller/powered'}]
    for mask in range(1, 64):
        m = copy.deepcopy(powered)
        for bit, idx in BUTTON_ELEMENT.items():
            if mask & (1 << bit):
                e = m['elements'][idx]
                e['from'][1] -= PRESS
                e['to'][1] -= PRESS
        save(m, os.path.join(ROOT, 'linked_controller', 'pressed_%d.json' % mask))
        overrides.append({'predicate': {'create:active': 1, 'create:buttons': mask / 64.0},
                          'model': 'create:item/linked_controller/pressed_%d' % mask})
    save({'parent': 'create:item/linked_controller/item', 'overrides': overrides}, os.path.join(ROOT, 'linked_controller.json'))


if __name__ == '__main__':
    main()
