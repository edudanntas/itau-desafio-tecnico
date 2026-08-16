#!/bin/bash
set -euo pipefail

ENDPOINT_URL="${DYNAMODB_ENDPOINT_URL:-http://dynamodb:8000}"
ACCOUNT_TABLE="${ACCOUNTS_TABLE_NAME:-Accounts}"
TRANSACTION_TABLE="${TRANSACTIONS_TABLE_NAME:-Transactions}"
REGION="${AWS_DEFAULT_REGION:-us-east-1}"

echo "Waiting for DynamoDB Local at ${ENDPOINT_URL}..."
until aws dynamodb list-tables --endpoint-url "${ENDPOINT_URL}" --region "${REGION}" >/dev/null 2>&1; do
  echo "  not ready yet, retrying in 2s..."
  sleep 2
done
echo "DynamoDB Local is ready."

if aws dynamodb describe-table --table-name "${ACCOUNT_TABLE}" --endpoint-url "${ENDPOINT_URL}" --region "${REGION}" >/dev/null 2>&1; then
  echo "Table '${ACCOUNT_TABLE}' already exists, skipping creation."
else
  echo "Creating table '${ACCOUNT_TABLE}'..."
  aws dynamodb create-table \
    --table-name "${ACCOUNT_TABLE}" \
    --attribute-definitions AttributeName=account_id,AttributeType=S \
    --key-schema AttributeName=account_id,KeyType=HASH \
    --billing-mode PAY_PER_REQUEST \
    --endpoint-url "${ENDPOINT_URL}" \
    --region "${REGION}" >/dev/null
  aws dynamodb wait table-exists \
    --table-name "${ACCOUNT_TABLE}" \
    --endpoint-url "${ENDPOINT_URL}" \
    --region "${REGION}"
  echo "Table '${ACCOUNT_TABLE}' created."
fi

if aws dynamodb describe-table --table-name "${TRANSACTION_TABLE}" --endpoint-url "${ENDPOINT_URL}" --region "${REGION}" >/dev/null 2>&1; then
  echo "Table '${TRANSACTION_TABLE}' already exists, skipping creation."
else
  echo "Creating table '${TRANSACTION_TABLE}'..."
  aws dynamodb create-table \
    --table-name "${TRANSACTION_TABLE}" \
    --attribute-definitions AttributeName=transaction_id,AttributeType=S \
    --key-schema AttributeName=transaction_id,KeyType=HASH \
    --billing-mode PAY_PER_REQUEST \
    --endpoint-url "${ENDPOINT_URL}" \
    --region "${REGION}" >/dev/null
  aws dynamodb wait table-exists \
    --table-name "${TRANSACTION_TABLE}" \
    --endpoint-url "${ENDPOINT_URL}" \
    --region "${REGION}"
  echo "Table '${TRANSACTION_TABLE}' created."
fi