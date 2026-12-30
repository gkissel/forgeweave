#!/usr/bin/env bash
# fabric-release-version.sh <tag> : the Minecraft and mod versions of a Fabric release tag, as GitHub step
# outputs. Without a tag it makes a rehearsal's up. Fails on a tag that is not a beta of this branch's
# Minecraft version, so that nothing else can go out through release-fabric.yml.
set -euo pipefail
branch_version=$(sed -n 's/^minecraft_version=//p' "$(dirname "$0")/../gradle.properties")
tag=${1:-mc${branch_version}-fabric-v0.0.0-beta.0}
if ! [[ "${tag}" =~ ^mc([0-9]+\.[0-9]+(\.[0-9]+)?)-fabric-v([0-9]+\.[0-9]+\.[0-9]+-beta\.[0-9]+)$ ]]; then
  echo "Expected a tag such as mc${branch_version}-fabric-v1.3.5-beta.1, got ${tag}" >&2
  exit 1
fi
if [ "${BASH_REMATCH[1]}" != "${branch_version}" ]; then
  echo "${tag} is for Minecraft ${BASH_REMATCH[1]}, but this commit builds for ${branch_version}" >&2
  exit 1
fi
echo "minecraft_version=${BASH_REMATCH[1]}"
echo "mod_version=${BASH_REMATCH[3]}"
