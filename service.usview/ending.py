"""Small playback state machine. Kodi time may temporarily be zero during buffering."""
class Ending:
    def __init__(self):
        self.seconds = None
        self.changed = None
        self.near = False
        self.prompted = False
        self.stopping = False

    def tick(self, pos, total, now, paused, has_next):
        if self.stopping or total < 180 or pos <= 0 or paused:
            self.changed = now
            return
        left = total - pos
        if self.seconds is None or abs(pos-self.seconds) > .2:
            self.changed = now
            self.seconds = pos
        self.near = left <= 90 and pos/total >= .9
        if not self.near:
            return
        if left <= .8 or now-self.changed >= 25:
            self.stopping = True
            return 'finish'
        if has_next and not self.prompted and left <= 85:
            self.prompted = True
            return 'offer'
