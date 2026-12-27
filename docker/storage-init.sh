#!/bin/sh
# Creates the photo bucket and lets anyone read files under products/, nothing else.
# Runs in the RustFS image (compose service storage-init, Testcontainers); safe to repeat.
# Production storage is set up by hand in the cloud, not by this script.
set -eu

url="$STORAGE_URL/$STORAGE_BUCKET"

s3() {
    curl --silent --show-error --fail-with-body --max-time 30 \
        --aws-sigv4 "aws:amz:$STORAGE_REGION:s3" \
        --user "$STORAGE_ACCESS_KEY:$STORAGE_SECRET_KEY" "$@"
}

s3 --head "$url" >/dev/null 2>&1 || s3 --request PUT "$url"

s3 --request PUT --header 'Content-Type: application/json' --data-binary @- "$url?policy=" <<JSON
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Principal": {"AWS": ["*"]},
    "Action": ["s3:GetObject"],
    "Resource": ["arn:aws:s3:::$STORAGE_BUCKET/products/*"]
  }]
}
JSON

echo "bucket $STORAGE_BUCKET is ready"
