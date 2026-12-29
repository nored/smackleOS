FROM ubuntu:24.04@sha256:541f4bc68ba6724c7bbf055e3f8e9fd1be134f690a5521a22e7904249ed82f09
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
    build-essential ca-certificates chrpath cpio debianutils diffstat file gawk git \
    iproute2 iputils-ping libacl1 liblz4-tool locales patch python3 python3-git \
    python3-jinja2 python3-pexpect python3-pip python3-subunit python3-venv socat \
    texinfo unzip wget xz-utils zstd bzip2 rsync libssl-dev libelf-dev flex bison bc \
    kmod device-tree-compiler && \
    locale-gen en_US.UTF-8 && rm -rf /var/lib/apt/lists/*
ENV LANG=en_US.UTF-8 LC_ALL=en_US.UTF-8
RUN install -d -o ubuntu -g ubuntu /work /work/build
USER ubuntu
WORKDIR /work
