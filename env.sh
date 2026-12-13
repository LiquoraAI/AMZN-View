export PATH=/opt/homebrew/opt/openjdk@17/bin:$PATH
set -e
B=buildtools
mkdir -p local; if [ ! -e local/key ]; then (umask 077; openssl rand -hex 32 > local/key); fi
mkdir -p out/lib out/app
