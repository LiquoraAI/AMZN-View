class SeekControl:
    """Coalesce remote repeats without building up a queue of future seeks."""
    def __init__(self):
        self.last = 0
        self.direction = ''

    def target(self, direction, now, position, duration):
        if direction not in ('left', 'right') or duration <= 1:
            return None
        if self.direction == direction and now - self.last < .65:
            return None
        self.last, self.direction = now, direction
        step = 10 if direction == 'right' else -10
        return max(0, min(position + step, duration - 1))

    def poll(self, window, player, now):
        direction = window.getProperty('AMZNSeek')
        if not direction:
            return
        window.clearProperty('AMZNSeek')
        target = self.target(direction, now, player.getTime(), player.getTotalTime())
        if target is not None:
            player.seekTime(target)
